package com.miqu3iasg.banking.shared.outbox;

import com.miqu3iasg.banking.shared.scheduler.Scheduler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduler for processing outbox events.
 *
 * <p>Triggers {@link OutboxProcessor#poolAndProcess()} on a fixed delay of {@code
 * outbox.processor.interval-ms} (default 5000 ms). {@link #getCronExpression()} returns a
 * five-second cron expression for the {@link Scheduler} contract, but scheduling comes from
 * {@code @Scheduled}, not from that string.
 *
 * <p>This bean owns the only {@code @Scheduled} trigger for the processor, so the outbox is polled
 * once per interval. Disabling {@code outbox.processor.enabled} removes both beans.
 */
@Slf4j
@Component
@ConditionalOnProperty(
        name = "outbox.processor.enabled",
        havingValue = "true",
        matchIfMissing = true)
@RequiredArgsConstructor
public class OutboxEventScheduler implements Scheduler {

    /** Processor that performs the actual batch poll and dispatch. */
    private final OutboxProcessor outboxProcessor;

    @Override
    public String getName() {
        return "OutboxEventScheduler";
    }

    @Override
    public String getCronExpression() {
        return "*/5 * * * * *";
    }

    /**
     * Scheduled entry point; delegates to the processor.
     *
     * <p>Scheduled with a fixed delay rather than the cron string returned by {@link
     * #getCronExpression()}.
     */
    @Scheduled(fixedDelayString = "${outbox.processor.interval-ms:5000}")
    public void processOutboxEvents() {
        execute();
    }

    /** {@link Scheduler} contract entry point; delegates to the processor. */
    @Override
    public void execute() {
        outboxProcessor.poolAndProcess();
    }
}
