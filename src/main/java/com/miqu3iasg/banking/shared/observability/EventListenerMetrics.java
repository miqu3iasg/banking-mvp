package com.miqu3iasg.banking.shared.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/**
 * Micrometer metrics for account domain event processing.
 *
 * <p>Records processing duration, success/failure counts, audit failures, and notification failures
 * tagged by event type.
 */
@Component
public class EventListenerMetrics {

    /** The Events Processed. */
    static final String EVENTS_PROCESSED = "banking.events.account.processed.total";

    /** The Processing Duration. */
    static final String PROCESSING_DURATION = "banking.events.account.processing.duration.seconds";

    /** The Audit Failures. */
    static final String AUDIT_FAILURES = "banking.events.account.audit.failures.total";

    /** The Notification Failures. */
    static final String NOTIFICATION_FAILURES =
            "banking.events.account.notification.failures.total";

    /** The Tag Event Type. */
    static final String TAG_EVENT_TYPE = "event_type";

    /** The Tag Result. */
    static final String TAG_RESULT = "result";

    /** The Tag Failure Reason. */
    static final String TAG_FAILURE_REASON = "reason";

    /** The Result Success. */
    static final String RESULT_SUCCESS = "success";

    /** The Result Failure. */
    static final String RESULT_FAILURE = "failure";

    /** The Registry. */
    private final MeterRegistry registry;

    /**
     * Constructs EventListenerMetrics with the given meter registry.
     *
     * @param registry the Micrometer meter registry, never {@code null}
     */
    public EventListenerMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /**
     * Records the processing of a domain event, timing the handler and incrementing success/failure
     * counters.
     *
     * @param eventType the event type tag
     * @param handler the event handler to execute and time
     */
    public void recordEventProcessed(String eventType, Runnable handler) {
        Timer timer =
                Timer.builder(PROCESSING_DURATION)
                        .description(
                                "Time to fully process a domain event including audit and notification")
                        .tag(TAG_EVENT_TYPE, eventType)
                        .publishPercentileHistogram()
                        .sla(Duration.ofMillis(100), Duration.ofMillis(500), Duration.ofSeconds(2))
                        .register(registry);

        long start = System.nanoTime();

        try {
            handler.run();

            timer.record(System.nanoTime() - start, TimeUnit.NANOSECONDS);

            incrementProcessed(eventType, RESULT_SUCCESS);

        } catch (Exception e) {
            timer.record(System.nanoTime() - start, TimeUnit.NANOSECONDS);

            incrementProcessed(eventType, RESULT_FAILURE);

            throw e;
        }
    }

    /**
     * Records an audit write failure during event processing.
     *
     * @param eventType the event type tag
     * @param reason the failure reason
     */
    public void recordAuditFailure(String eventType, String reason) {
        Counter.builder(AUDIT_FAILURES)
                .description("Number of audit write failures during event processing")
                .tag(TAG_EVENT_TYPE, eventType)
                .tag(TAG_FAILURE_REASON, reason)
                .register(registry)
                .increment();
    }

    /**
     * Records a notification delivery failure during event processing.
     *
     * @param eventType the event type tag
     * @param reason the failure reason
     */
    public void recordNotificationFailure(String eventType, String reason) {
        Counter.builder(NOTIFICATION_FAILURES)
                .description("Number of notification delivery failures during event processing")
                .tag(TAG_EVENT_TYPE, eventType)
                .tag(TAG_FAILURE_REASON, reason)
                .register(registry)
                .increment();
    }

    private void incrementProcessed(String eventType, String result) {
        Counter.builder(EVENTS_PROCESSED)
                .description("Total number of account domain events processed")
                .tag(TAG_EVENT_TYPE, eventType)
                .tag(TAG_RESULT, result)
                .register(registry)
                .increment();
    }
}
