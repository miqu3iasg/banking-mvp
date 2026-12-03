package com.miqu3iasg.banking.shared.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miqu3iasg.banking.shared.exception.IdempotencyCacheCorruptException;
import com.miqu3iasg.banking.shared.exception.PurgeInterruptedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists and queries idempotency keys for exactly-once request processing.
 *
 * <p>Claims keys via {@code INSERT ... ON CONFLICT DO NOTHING}, stores serialized responses, and
 * supports winner/loser contention where concurrent requests with the same key await the winner's
 * completion. Expired keys are purged in batches by {@link IdempotencyPurgeScheduler}.
 *
 * <p>All mutating methods run in their own transaction ({@code Propagation.REQUIRES_NEW}) so
 * idempotency records commit independently of the caller's transaction, per ADR-010.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    /** The Purge Batch Size. */
    private static final int PURGE_BATCH_SIZE = 1_000;

    /** The Purge Max Batches. */
    private static final int PURGE_MAX_BATCHES = 500;

    /** The Purge Batch Delay Ms. */
    private static final long PURGE_BATCH_DELAY_MS = 100L;

    /** The Await Max Attempts. */
    private static final int AWAIT_MAX_ATTEMPTS = 100;

    /** The Await Poll Ms. */
    private static final long AWAIT_POLL_MS = 100L;

    /** The Repository. */
    private final IdempotencyKeyRepository repository;

    /** The Object Mapper. */
    private final ObjectMapper objectMapper;

    /** The Metrics. */
    private final IdempotencyMetrics metrics;

    /** The Clock. */
    private final Clock clock;

    /**
     * Finds a cached response for the given key and type, if completed and not expired.
     *
     * @param key the idempotency key, never {@code null}
     * @param responseType the expected response type, never {@code null}
     * @param <T> the response type
     * @return the deserialized cached response, or empty if none exists
     */
    @Transactional(readOnly = true)
    public <T> Optional<T> findCachedResponse(String key, Class<T> responseType) {
        Optional<IdempotencyKey> record =
                repository
                        .findByKey(key)
                        .filter(ik -> !ik.isExpiredAt(clock))
                        .filter(ik -> ik.getStatus() == IdempotencyKeyStatus.COMPLETED);

        boolean hit = record.isPresent();

        String operationType = record.map(IdempotencyKey::getOperationType).orElse("unknown");

        return metrics.timeLookup(
                operationType,
                hit,
                () ->
                        record.map(
                                ik -> {
                                    log.debug(
                                            "Idempotency cache HIT: key=[{}] operation=[{}]",
                                            key,
                                            ik.getOperationType());

                                    return deserialize(ik.getResponseBody(), responseType);
                                }));
    }

    /**
     * Marks a key as processed with a serialized response, in a new transaction.
     *
     * @param key the idempotency key, never {@code null}
     * @param operationType the operation type, never {@code null}
     * @param response the response object to serialize, never {@code null}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markProcessed(String key, String operationType, Object response) {
        String responseBody = serialize(response);

        metrics.timeStore(operationType, () -> persistKey(key, operationType, responseBody));
    }

    /**
     * Persists a completed idempotency key record, swallowing duplicate key violations caused by
     * concurrent committers.
     *
     * @param key the idempotency key
     * @param operationType the operation type
     * @param responseBody the serialized response body
     */
    private void persistKey(String key, String operationType, String responseBody) {
        try {
            IdempotencyKey record =
                    IdempotencyKey.create(
                            key,
                            operationType,
                            responseBody,
                            IdempotencyKeyStatus.COMPLETED,
                            clock);

            repository.save(record);

            log.debug(
                    "Idempotency key stored: key=[{}] operation=[{}] expires=[{}]",
                    key,
                    operationType,
                    record.getExpiresAt());

        } catch (DataIntegrityViolationException e) {
            metrics.recordDuplicateCommit(operationType);

            log.debug("Idempotency key [{}] already committed by concurrent request (safe)", key);
        }
    }

    /**
     * Claims an idempotency key by inserting it as PENDING. Returns true if the caller is the
     * winner (first to claim), false if another request already claimed it.
     *
     * @param key the idempotency key, never {@code null}
     * @param operationType the operation type, never {@code null}
     * @return {@code true} if this caller won the claim
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean claimKey(String key, String operationType) {
        Instant now = Instant.now(clock);

        Instant expires = now.plus(IdempotencyKey.RETENTION);

        int inserted = repository.insertIfAbsent(key, operationType, now, expires);

        boolean winner = inserted == 1;

        if (!winner) {
            log.debug("Idempotency key [{}] already claimed by concurrent request", key);
            metrics.recordDuplicateCommit(operationType);
        }

        return winner;
    }

    /**
     * Completes an idempotency key with a serialized response, in a new transaction.
     *
     * @param key the idempotency key, never {@code null}
     * @param operationType the operation type, never {@code null}
     * @param response the response object to serialize, never {@code null}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void completeKey(String key, String operationType, Object response) {
        String responseBody = serialize(response);

        metrics.timeStore(
                operationType,
                () -> {
                    repository
                            .findByKey(key)
                            .ifPresent(
                                    ik -> {
                                        ik.complete(responseBody);
                                        repository.save(ik);
                                        log.debug(
                                                "Idempotency key completed: key=[{}] operation=[{}]",
                                                key,
                                                operationType);
                                    });
                });
    }

    /**
     * Polls for a completed response for the given key, up to {@link #AWAIT_MAX_ATTEMPTS} attempts
     * with {@link #AWAIT_POLL_MS} ms between polls. Used by losing threads in contention.
     *
     * @param key the idempotency key, never {@code null}
     * @param responseType the expected response type, never {@code null}
     * @param <T> the response type
     * @return the deserialized response, or empty if not completed in time
     */
    public <T> Optional<T> awaitCompletedResponse(String key, Class<T> responseType) {
        for (int attempt = 0; attempt < AWAIT_MAX_ATTEMPTS; attempt++) {
            Optional<T> result = pollForCompletion(key, responseType);

            if (result.isPresent()) {
                log.debug("Loser thread resolved key=[{}] after {} poll(s)", key, attempt + 1);
                return result;
            }

            try {
                Thread.sleep(AWAIT_POLL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        log.warn(
                "Timed out waiting for idempotency key=[{}] to complete after {}ms",
                key,
                (long) AWAIT_MAX_ATTEMPTS * AWAIT_POLL_MS);

        return Optional.empty();
    }

    /**
     * Polls the repository for a completed, non-expired key.
     *
     * @param key the idempotency key, never {@code null}
     * @param responseType the expected response type, never {@code null}
     * @param <T> the response type
     * @return the deserialized response, or empty if not found
     */
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public <T> Optional<T> pollForCompletion(String key, Class<T> responseType) {
        return repository
                .findByKey(key)
                .filter(ik -> ik.getStatus() == IdempotencyKeyStatus.COMPLETED)
                .filter(ik -> !ik.isExpiredAt(clock))
                .map(ik -> deserialize(ik.getResponseBody(), responseType));
    }

    /**
     * Deletes a PENDING idempotency key after an operation failure, so a retry can re-claim it.
     *
     * @param key the idempotency key, never {@code null}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deletePendingKey(String key) {
        repository
                .findByKey(key)
                .filter(ik -> ik.getStatus() == IdempotencyKeyStatus.PENDING)
                .ifPresent(
                        ik -> {
                            repository.delete(ik);
                            log.debug(
                                    "Deleted PENDING idempotency key=[{}] after operation failure",
                                    key);
                        });
    }

    /**
     * Internal method to purge expired idempotency keys. Called by {@link
     * IdempotencyPurgeScheduler}. Failures are logged but not rethrown so the scheduler thread
     * survives.
     */
    void purgeExpiredKeysInternal() {
        log.info("Idempotency purge job starting");

        Instant start = Instant.now(clock);

        int totalDeleted = 0;

        try {
            totalDeleted = metrics.timePurge(this::purgeInBatches);

            long elapsedMs = Duration.between(start, Instant.now(clock)).toMillis();

            log.info(
                    "Idempotency purge complete: deleted={} durationMs={}",
                    totalDeleted,
                    elapsedMs);

            metrics.recordPurgeSuccess(totalDeleted);

        } catch (Exception e) {
            log.error("Idempotency purge failed after deleting {} records", totalDeleted, e);

            metrics.recordPurgeFailure(e.getClass().getSimpleName());
            // Intentionally not rethrown; the scheduler thread must survive failures.
        }
    }

    private int purgeInBatches() {
        int totalDeleted = 0;

        int batchCount = 0;

        int deleted;

        do {
            deleted = repository.deleteExpiredBefore(Instant.now(clock), PURGE_BATCH_SIZE);
            totalDeleted += deleted;
            batchCount++;

            log.debug(
                    "Purge batch {}: deleted={} runningTotal={}",
                    batchCount,
                    deleted,
                    totalDeleted);

            metrics.recordPurgeBatch(deleted);

            if (deleted == PURGE_BATCH_SIZE && batchCount < PURGE_MAX_BATCHES) {
                sleepBetweenBatches();
            }

        } while (deleted == PURGE_BATCH_SIZE && batchCount < PURGE_MAX_BATCHES);

        if (batchCount >= PURGE_MAX_BATCHES && deleted == PURGE_BATCH_SIZE) {
            log.warn(
                    "Purge capped at {} batches; expired records may remain; consider tuning RETENTION or batch size",
                    PURGE_MAX_BATCHES);

            metrics.recordPurgeCapped();
        }

        return totalDeleted;
    }

    private void sleepBetweenBatches() {
        try {
            Thread.sleep(PURGE_BATCH_DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PurgeInterruptedException(e);
        }
    }

    private String serialize(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            log.warn(
                    "Failed to serialise idempotency payload for type [{}]; caching skipped",
                    obj.getClass().getName(),
                    e);
            return "{}";
        }
    }

    private <T> T deserialize(String payload, Class<T> type) {
        try {
            return objectMapper.readValue(payload, type);
        } catch (JsonProcessingException e) {
            throw new IdempotencyCacheCorruptException(type, payload, e);
        }
    }
}
