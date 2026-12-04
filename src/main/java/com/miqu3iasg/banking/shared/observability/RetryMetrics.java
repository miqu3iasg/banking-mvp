package com.miqu3iasg.banking.shared.observability;

/**
 * Metrics sink for lock-retry attempts.
 *
 * <p>Implemented by {@code AccountMetrics} and {@code TransactionMetrics}. {@code
 * TransactionRetryListener} calls it for each retryable failure only, so non-retryable errors are
 * logged but not counted here.
 */
public interface RetryMetrics {

    /**
     * Records a lock retry attempt for the given action.
     *
     * @param action the action being retried, or {@code "-"} when the retry context has none
     * @param attempt the 1-based attempt number that just failed
     */
    void recordLockRetry(String action, int attempt);
}
