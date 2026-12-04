package com.miqu3iasg.banking.shared.outbox;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Processes pending outbox events on a fixed schedule.
 *
 * <p>Fetches up to {@link #BATCH_SIZE} pending events with pessimistic locking, dispatches each one
 * to the {@link OutboxEventDispatcher} registered for its event type, and records the outcome.
 * Failed events stay pending and are retried on a later poll until they exhaust {@link
 * OutboxEvent#MAX_ATTEMPTS}, at which point they become {@link OutboxStatus#FAILED}.
 *
 * <p>Retries are <em>not</em> delayed by the computed backoff: eligibility is the repository's
 * {@code lastAttemptAt < now} filter, so a failed event is retried on the next poll (every {@code
 * outbox.processor.interval-ms}, default five seconds). {@link #nextRetryAt} only feeds the warning
 * log.
 *
 * <p>The whole batch runs inside {@link #poolAndProcess}'s transaction. {@link
 * #commitDispatchOutcome} is private and self-invoked, so Spring's proxy does not apply its {@code
 * REQUIRES_NEW}: outcomes commit with the batch rather than per event.
 *
 * <p>Enabled unless {@code outbox.processor.enabled=false}. Note that {@link OutboxEventScheduler}
 * also calls this processor on its own schedule, so the batch is polled twice per interval.
 */
@Slf4j
@Component
@ConditionalOnProperty(
        name = "outbox.processor.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class OutboxProcessor {

    /** Maximum events fetched and dispatched per poll. */
    private static final int BATCH_SIZE = 50;

    /**
     * Base for the retry instant only used in log messages. Not consulted by the repository query.
     */
    private static final Duration BASE_BACKOFF = Duration.ofSeconds(10);

    /** Locked batch source for pending events. */
    private final OutboxRepository outboxRepository;

    /** Dispatch strategy per event type, built once at construction. */
    private final Map<String, OutboxEventDispatcher> dispatchers;

    /**
     * Constructs the processor and indexes the available dispatchers by event type.
     *
     * <p>The map is built with {@link Collectors#toMap}; two beans declaring the same {@link
     * OutboxEventDispatcher#eventType()} make construction fail, which surfaces at startup rather
     * than at dispatch time.
     *
     * @param outboxRepositoryValue the repository used to fetch pending events
     * @param dispatchersValue every dispatcher bean in the context
     */
    public OutboxProcessor(
            OutboxRepository outboxRepositoryValue, List<OutboxEventDispatcher> dispatchersValue) {
        this.outboxRepository = outboxRepositoryValue;

        this.dispatchers =
                dispatchersValue.stream()
                        .collect(
                                Collectors.toMap(
                                        OutboxEventDispatcher::eventType, Function.identity()));

        log.info(
                "OutboxProcessor initialized with {} dispatcher(s): {}",
                dispatchersValue.size(),
                this.dispatchers.keySet());
    }

    /**
     * Scheduled entry point that processes one batch of pending events.
     *
     * <p>Runs in a transaction and is triggered by a fixed delay of {@code
     * outbox.processor.interval-ms} (default 5000 ms) after the previous run completes, not at a
     * fixed rate.
     */
    @Transactional
    @Scheduled(fixedDelayString = "${outbox.processor.interval-ms:5000}")
    public void poolAndProcess() {
        executeInternal();
    }

    /**
     * Fetches and processes one batch. Called by {@link #poolAndProcess}; the name and package
     * visibility are kept for tests, not for the scheduler.
     */
    void executeInternal() {
        Instant retryBefore = Instant.now();

        List<OutboxEvent> batch =
                outboxRepository.findPendingForProcessing(retryBefore, BATCH_SIZE);

        if (batch.isEmpty()) {
            return;
        }

        log.debug("OutboxProcessor polling: found {} pending event(s)", batch.size());

        batch.forEach(this::processEvent);
    }

    /**
     * Dispatches one event and records the outcome.
     *
     * <p>An unregistered event type is treated as a failed attempt, so it is retried on later polls
     * and ends {@link OutboxStatus#FAILED} once attempts are exhausted. A dispatcher exception
     * follows the same path and is not rethrown, so the remaining events in the batch are still
     * processed. A failure of the outcome save itself is not caught and aborts the batch.
     *
     * @param event the locked event to process
     */
    private void processEvent(OutboxEvent event) {
        OutboxEventDispatcher dispatcher = dispatchers.get(event.getEventType());

        if (dispatcher == null) {
            log.error(
                    "No dispatcher registered for eventType={} outboxEventId={}; marking FAILED",
                    event.getEventType(),
                    event.getId());

            event.markAttemptFailed();

            commitDispatchOutcome(event);

            return;
        }

        try {
            dispatcher.dispatch(event);

            event.markProcessed();

            commitDispatchOutcome(event);

            log.debug(
                    "Outbox event processed: id={} eventType={} aggregateId={}",
                    event.getId(),
                    event.getEventType(),
                    event.getAggregateId());

        } catch (Exception ex) {
            event.markAttemptFailed();

            commitDispatchOutcome(event);

            if (event.isExhausted()) {
                log.error(
                        "Outbox event exhausted after {} attempts; marked FAILED: id={} eventType={} aggregateId={} cause={}",
                        OutboxEvent.MAX_ATTEMPTS,
                        event.getId(),
                        event.getEventType(),
                        event.getAggregateId(),
                        ex.getMessage(),
                        ex);
            } else {
                Instant nextRetry = nextRetryAt(event.getAttempts());

                log.warn(
                        "Outbox event attempt {}/{} failed; next retry after {}: id={} eventType={} aggregateId={} cause={}",
                        event.getAttempts(),
                        OutboxEvent.MAX_ATTEMPTS,
                        nextRetry,
                        event.getId(),
                        event.getEventType(),
                        event.getAggregateId(),
                        ex.getMessage());
            }
        }
    }

    /**
     * Saves the outcome state.
     *
     * <p>The method is private and called on {@code this}, so the {@code REQUIRES_NEW} annotation
     * has no effect through Spring's proxy: the save participates in the batch transaction opened
     * by {@link #poolAndProcess}.
     *
     * @param event the event whose status and attempt counters changed
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    private void commitDispatchOutcome(OutboxEvent event) {
        outboxRepository.save(event);
    }

    /**
     * Calculates the retry instant reported in the failure warning, using exponential growth from
     * {@link #BASE_BACKOFF}.
     *
     * <p>This value is informational only: the repository does not compare against it, so the next
     * poll retries the event regardless. After N recorded attempts it yields {@code 10s * 2^(N-1)}.
     *
     * @param attempts the current attempt count after the failure just recorded
     * @return the retry instant quoted in the log
     */
    private Instant nextRetryAt(int attempts) {
        long backoffSeconds = BASE_BACKOFF.toSeconds() * (1L << (attempts - 1));

        return Instant.now().plusSeconds(backoffSeconds);
    }
}
