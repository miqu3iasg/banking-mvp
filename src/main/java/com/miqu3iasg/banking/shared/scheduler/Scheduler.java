package com.miqu3iasg.banking.shared.scheduler;

/**
 * Common interface for the application's schedulers.
 *
 * <p>Gives every scheduled job the same shape: a name, a cron expression and an executable method.
 * The cron value is informational only; Spring scheduling comes from the {@code @Scheduled}
 * annotation on each implementation, so the two can disagree. Implementations are {@code
 * IdempotencyPurgeScheduler} and {@code OutboxEventScheduler}.
 */
public interface Scheduler {

    /** Runs the scheduler's main logic. */
    void execute();

    /**
     * Returns the scheduler's name, used for logging and identification.
     *
     * @return the scheduler name
     */
    String getName();

    /**
     * Returns the cron expression describing the intended schedule.
     *
     * <p>This value is not used to register the job; it is a declaration for operators and tests.
     *
     * @return the cron expression
     */
    String getCronExpression();
}
