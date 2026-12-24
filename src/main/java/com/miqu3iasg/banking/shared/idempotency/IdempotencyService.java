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
 * <p>The claim ({@code claimKey}) and completion-polling ({@code pollForCompletion}) methods use
 * {@code Propagation.REQUIRES_NEW} so that an idempotency record commits independently of the
 * caller's business transaction. This is required for winner/loser contention: the losing thread
 * must be able to observe the winner's committed row. {@code deletePendingKey} also uses
 * {@code REQUIRES_NEW} so that a failed operation's pending key is removed independently of the
 * caller's transaction rollback.
 *
 * <p>Per ADR-010, {@link #completeKey} runs inside the caller's transaction (no
 * {@code REQUIRES_NEW}), so the key is only marked {@code COMPLETED} after the business
 * transaction commits successfully. If the business transaction rolls back, the key completion is
 * also rolled back, leaving the key PENDING and re-claimable.
 *
 * <p>Purge batches commit individually through the repository's own {@code @Transactional}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    /** Rows deleted per purge batch. */
    private static final int PURGE_BATCH_SIZE = 1_000;

    /** Hard cap on batches per purge run, bounding one run to 500,000 rows. */
    private static final int PURGE_MAX_BATCHES = 500;

    /** Pause between full purge batches, throttling sustained delete load. */
    private static final long PURGE_BATCH_DELAY_MS = 100L;

    /** Maximum polls a losing request performs while waiting for the winner. */
    private static final int AWAIT_MAX_ATTEMPTS = 100;

    /** Delay between winner-completion polls, giving a total wait of roughly 10 seconds. */
    private static final long AWAIT_POLL_MS = 100L;

    /** Persistence and lookup gateway for idempotency rows. */
    private final IdempotencyKeyRepository repository;

    /** Serializes responses for storage and deserializes them on replay. */
    private final ObjectMapper objectMapper;

    /** Records lookup, store and purge metrics. */
    private final IdempotencyMetrics metrics;

    /** Clock used for creation, expiry and purge cutoffs; injectable for tests. */
    private final Clock clock;

    /**
     * Looks up a completed, unexpired response for the given key.
     *
     * <p>Returns empty in three situations the caller cannot distinguish from the result alone: no
     * record exists, the record has expired, or the record is still {@code PENDING} (another
     * request holds the claim).
     *
     * <p>Read-only and unlocked: a concurrent writer may complete the key between this lookup and a
     * subsequent {@link #claimKey} call, in which case the claim loses and the caller must wait for
     * the winner.
     *
     * @param ownerId the owning scope, never {@code null}
     * @param key the idempotency key, never {@code null}
     * @param responseType the expected response type, never {@code null}
     * @param <T> the response type
     * @return the deserialized cached response, or empty when no completed, unexpired record exists
     */
    @Transactional(readOnly = true)
    public <T> Optional<T> findCachedResponse(String ownerId, String key, Class<T> responseType) {
        Optional<IdempotencyKey> record =
                repository
                        .findByOwnerIdAndKey(ownerId, key)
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
     * Inserts a {@code COMPLETED} key with a serialized response, in a new transaction.
     *
     * <p>Unlike {@link #completeKey}, this does not require a prior claim: it writes a fresh row
     * and swallows a duplicate-key violation if a concurrent request already stored the same key.
     * It is not called by the current request paths; the executor uses {@link #claimKey} plus
     * {@link #completeKey}.
     *
     * @param ownerId the owning scope, never {@code null}
     * @param key the idempotency key, never {@code null}
     * @param operationType the operation type, never {@code null}
     * @param response the response object to serialize, never {@code null}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markProcessed(String ownerId, String key, String operationType, Object response) {
        String responseBody = serialize(response);

        metrics.timeStore(
                operationType, () -> persistKey(ownerId, key, operationType, responseBody));
    }

    /**
     * Persists a completed idempotency key record, swallowing duplicate key violations caused by
     * concurrent committers.
     *
     * <p>The duplicate is treated as success because the other request stored an equivalent
     * response for the same key; it is counted on the duplicate-commit counter rather than
     * propagated to the caller.
     *
     * @param ownerId the owning scope
     * @param key the idempotency key
     * @param operationType the operation type
     * @param responseBody the serialized response body
     */
    private void persistKey(String ownerId, String key, String operationType, String responseBody) {
        try {
            IdempotencyKey record =
                    IdempotencyKey.create(
                            ownerId,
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
     * Claims an idempotency key by inserting it as {@code PENDING}, in a new transaction.
     *
     * <p>The claim is a single {@code INSERT ... ON CONFLICT DO NOTHING}, so exactly one of a set
     * of concurrent callers sees the insert succeed. A {@code false} result also covers a key that
     * is already {@code COMPLETED} or expired but not yet purged: the loser must then look the key
     * up again rather than assume it is still in flight.
     *
     * @param ownerId the owning scope, never {@code null}
     * @param key the idempotency key, never {@code null}
     * @param operationType the operation type, never {@code null}
     * @return {@code true} if this caller won the claim
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean claimKey(String ownerId, String key, String operationType) {
        Instant now = Instant.now(clock);

        Instant expires = now.plus(IdempotencyKey.RETENTION);

        int inserted = repository.insertIfAbsent(ownerId, key, operationType, now, expires);

        boolean winner = inserted == 1;

        if (!winner) {
            log.debug("Idempotency key [{}] already claimed by concurrent request", key);
            metrics.recordDuplicateCommit(operationType);
        }

        return winner;
    }

    /**
     * Completes an existing key with a serialized response, in the caller's transaction.
     *
     * <p>Per ADR-010, key completion happens inside the caller's transaction so that the key is
     * only marked {@code COMPLETED} after the business transaction commits successfully. If the
     * business transaction rolls back, the key completion is also rolled back, leaving the key
     * PENDING and re-claimable.
     *
     * <p>Updates the row in place and is a no-op when the key is absent, for example because the
     * purge job removed an expired row while the operation was running. A {@code null} response is
     * serialized as the JSON literal {@code null} and used by void operations.
     *
     * @param ownerId the owning scope, never {@code null}
     * @param key the idempotency key, never {@code null}
     * @param operationType the operation type, never {@code null}
     * @param response the response object to serialize, may be {@code null} for void operations
     */
    @Transactional
    public void completeKey(String ownerId, String key, String operationType, Object response) {
        String responseBody = serialize(response);

        metrics.timeStore(
                operationType,
                () -> {
                    repository
                            .findByOwnerIdAndKey(ownerId, key)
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
     * with {@link #AWAIT_POLL_MS} ms between polls, for roughly ten seconds in total.
     *
     * <p>Used by losing threads in contention. An interrupt restores the interrupt flag and ends
     * the wait early; both a timeout and an interrupt return empty, so the caller cannot tell them
     * apart and reports an {@code IdempotencyTimeoutException}.
     *
     * @param ownerId the owning scope, never {@code null}
     * @param key the idempotency key, never {@code null}
     * @param responseType the expected response type, never {@code null}
     * @param <T> the response type
     * @return the deserialized response, or empty if not completed in time
     */
    public <T> Optional<T> awaitCompletedResponse(
            String ownerId, String key, Class<T> responseType) {
        for (int attempt = 0; attempt < AWAIT_MAX_ATTEMPTS; attempt++) {
            Optional<T> result = pollForCompletion(ownerId, key, responseType);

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
     * Polls the repository for a completed, non-expired key in a separate read-only transaction.
     *
     * <p>{@code REQUIRES_NEW} is required here: the polling thread must observe the winner's
     * committed row, which an outer transaction's snapshot would hide.
     *
     * @param ownerId the owning scope, never {@code null}
     * @param key the idempotency key, never {@code null}
     * @param responseType the expected response type, never {@code null}
     * @param <T> the response type
     * @return the deserialized response, or empty if not found
     */
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public <T> Optional<T> pollForCompletion(String ownerId, String key, Class<T> responseType) {
        return repository
                .findByOwnerIdAndKey(ownerId, key)
                .filter(ik -> ik.getStatus() == IdempotencyKeyStatus.COMPLETED)
                .filter(ik -> !ik.isExpiredAt(clock))
                .map(ik -> deserialize(ik.getResponseBody(), responseType));
    }

    /**
     * Deletes a {@code PENDING} idempotency key after an operation failure, so a retry can re-claim
     * it.
     *
     * <p>Only pending rows are removed: if the key was already completed, it stays replayable and
     * the failure is not allowed to erase a successful response.
     *
     * @param ownerId the owning scope, never {@code null}
     * @param key the idempotency key, never {@code null}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deletePendingKey(String ownerId, String key) {
        repository
                .findByOwnerIdAndKey(ownerId, key)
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
     * Purges expired idempotency keys in batches, recording timing and outcome metrics.
     *
     * <p>Called by {@link IdempotencyPurgeScheduler}. Failures are logged and counted but not
     * rethrown, so the scheduler thread survives and the next run can retry.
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

    /**
     * Deletes expired rows batch by batch until a batch is not full or the cap is reached.
     *
     * <p>Each batch deletes at most {@link #PURGE_BATCH_SIZE} rows and pauses {@link
     * #PURGE_BATCH_DELAY_MS} between full batches, so a large backlog does not hold the database in
     * one long delete. At most {@link #PURGE_MAX_BATCHES} batches run per invocation; hitting that
     * cap is recorded as a warning because expired rows remain.
     *
     * @return the total number of rows deleted in this run
     */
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

    /**
     * Pauses between full purge batches, converting an interrupt into {@link
     * PurgeInterruptedException} after restoring the interrupt flag.
     */
    private void sleepBetweenBatches() {
        try {
            Thread.sleep(PURGE_BATCH_DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PurgeInterruptedException(e);
        }
    }

    /**
     * Serializes a response for storage, falling back to {@code "{}"} when Jackson cannot write it.
     *
     * <p>A serialization failure must not fail the business operation, which has already succeeded
     * by this point; the fallback keeps the key complete and replayable with an empty object.
     *
     * @param obj the response to serialize, may be {@code null}
     * @return the JSON text, never {@code null}
     */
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

    /**
     * Deserializes a stored response, converting a malformed payload into {@link
     * IdempotencyCacheCorruptException} so the caller fails loudly instead of serving wrong data.
     *
     * @param payload the stored JSON text
     * @param type the expected response type
     * @param <T> the response type
     * @return the deserialized response
     */
    private <T> T deserialize(String payload, Class<T> type) {
        try {
            return objectMapper.readValue(payload, type);
        } catch (JsonProcessingException e) {
            throw new IdempotencyCacheCorruptException(type, payload, e);
        }
    }
}
