package com.miqu3iasg.banking.shared.observability;

/** Metrics interface for recording lock retry attempts. */
public interface RetryMetrics {

    /**
     * Records a lock retry attempt for the given action.
     *
     * @param action the action being retried
     * @param attempt the attempt number
     */
    void recordLockRetry(String action, int attempt);
}
