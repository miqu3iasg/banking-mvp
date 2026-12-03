package com.miqu3iasg.banking.shared.idempotency;

import com.miqu3iasg.banking.shared.scheduler.Scheduler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduler for purging expired idempotency keys.
 *
 * <p>Runs daily at 00:00 ({@code 0 0 0 * * *}) and delegates to {@link
 * IdempotencyService#purgeExpiredKeysInternal()}, which deletes expired rows in batches and
 * swallows failures so the scheduler thread survives.
 *
 * <p>Unlike {@code PixExpirationScheduler}, this job is not annotated with {@code @SchedulerLock},
 * so every application instance runs it; deletion is keyed by expiry, so concurrent runs are safe
 * but redundant.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotencyPurgeScheduler implements Scheduler {

    /** Service that performs the batched purge and owns the failure handling. */
    private final IdempotencyService idempotencyService;

    @Override
    public String getName() {
        return "IdempotencyPurgeScheduler";
    }

    @Override
    public String getCronExpression() {
        return "0 0 0 * * *";
    }

    /**
     * Scheduled entry point that purges expired idempotency keys.
     *
     * <p>Delegates to {@link IdempotencyService#purgeExpiredKeysInternal()}; the test suite calls
     * this method directly instead of waiting for the cron trigger.
     */
    @Scheduled(cron = "0 0 0 * * *")
    public void purgeExpiredKeys() {
        execute();
    }

    /** Scheduler contract entry point; delegates to the service's batched purge. */
    @Override
    public void execute() {
        idempotencyService.purgeExpiredKeysInternal();
    }
}
