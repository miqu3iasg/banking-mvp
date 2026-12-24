package com.miqu3iasg.banking.shared.outbox;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Processes pending outbox events on a fixed schedule.
 *
 * <p>Fetches up to {@link #BATCH_SIZE} pending events with pessimistic locking, dispatches each one
 * to the {@link OutboxEventDispatcher} registered for its event type, and records the outcome.
 * Failed events stay pending and are retried on a later poll until they exhaust {@link
 * OutboxEvent#MAX_ATTEMPTS}, at which point they become {@link OutboxStatus#FAILED}.
 *
 * <p>A failed event is retried only after its {@code nextAttemptAt} instant, using exponential
 * backoff ({@code 10s * 2^(attempts-1)}). After {@link OutboxEvent#MAX_ATTEMPTS} failed attempts it
 * becomes {@link OutboxStatus#FAILED} and is never selected again.
 *
 * <p>The whole batch runs inside {@link #poolAndProcess}'s transaction; outcomes commit with the
 * batch rather than per event. A failure of an outcome save rolls the batch back, so events are
 * dispatched at least once.
 *
 * <p>Enabled unless {@code outbox.processor.enabled=false}. Scheduling is owned by {@link
 * OutboxEventScheduler} alone so each interval polls once.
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
     * Processes one batch of pending events in a transaction.
     *
     * <p>Invoked by {@link OutboxEventScheduler} on its fixed-delay schedule; not annotated with
     * {@code @Scheduled} itself to avoid polling twice per interval.
     */
    @Transactional
    public void poolAndProcess() {
        executeInternal();
    }

    /**
     * Fetches and processes one batch. Called by {@link #poolAndProcess}; the name and package
     * visibility are kept for tests, not for the scheduler.
     */
    void executeInternal() {
        Instant now = Instant.now();

        List<OutboxEvent> batch = outboxRepository.findPendingForProcessing(now, BATCH_SIZE);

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
                log.warn(
                        "Outbox event attempt {}/{} failed; next retry after {}: id={} eventType={} aggregateId={} cause={}",
                        event.getAttempts(),
                        OutboxEvent.MAX_ATTEMPTS,
                        event.getNextAttemptAt(),
                        event.getId(),
                        event.getEventType(),
                        event.getAggregateId(),
                        ex.getMessage());
            }
        }
    }

    /**
     * Saves the outcome state within the batch transaction opened by {@link #poolAndProcess}.
     *
     * @param event the event whose status and attempt counters changed
     */
    private void commitDispatchOutcome(OutboxEvent event) {
        outboxRepository.save(event);
    }
}
