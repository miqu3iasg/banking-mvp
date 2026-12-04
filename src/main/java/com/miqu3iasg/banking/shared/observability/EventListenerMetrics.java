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
 * tagged by event type. Meters are looked up by name on each call, so the registry owns a single
 * instrument per tag combination.
 */
@Component
public class EventListenerMetrics {

    /** Counter of processed events, tagged by event type and result. */
    static final String EVENTS_PROCESSED = "banking.events.account.processed.total";

    /** Timer for full event handling, including audit and notification, with an SLA histogram. */
    static final String PROCESSING_DURATION = "banking.events.account.processing.duration.seconds";

    /** Counter of audit write failures, tagged by event type and reason. */
    static final String AUDIT_FAILURES = "banking.events.account.audit.failures.total";

    /** Counter of notification delivery failures, tagged by event type and reason. */
    static final String NOTIFICATION_FAILURES =
            "banking.events.account.notification.failures.total";

    /** Tag holding the domain event type. */
    static final String TAG_EVENT_TYPE = "event_type";

    /** Tag holding the outcome, {@code success} or {@code failure}. */
    static final String TAG_RESULT = "result";

    /** Tag holding a short failure reason. */
    static final String TAG_FAILURE_REASON = "reason";

    /** Result tag value for a successful handler run. */
    static final String RESULT_SUCCESS = "success";

    /** Result tag value for a handler that threw. */
    static final String RESULT_FAILURE = "failure";

    /** Registry that owns the meters. */
    private final MeterRegistry registry;

    /**
     * Constructs EventListenerMetrics with the given meter registry.
     *
     * @param registryValue the Micrometer registry that owns the meters
     */
    public EventListenerMetrics(MeterRegistry registryValue) {
        this.registry = registryValue;
    }

    /**
     * Records the processing of a domain event, timing the handler and incrementing success/failure
     * counters.
     *
     * <p>The timer publishes a percentile histogram with SLA buckets at 100 ms, 500 ms and 2 s. The
     * duration is recorded on both outcomes, and a handler exception is rethrown unchanged.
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

    /**
     * Increments the processed-events counter for the given outcome.
     *
     * @param eventType the event type tag
     * @param result {@code success} or {@code failure}
     */
    private void incrementProcessed(String eventType, String result) {
        Counter.builder(EVENTS_PROCESSED)
                .description("Total number of account domain events processed")
                .tag(TAG_EVENT_TYPE, eventType)
                .tag(TAG_RESULT, result)
                .register(registry)
                .increment();
    }
}
