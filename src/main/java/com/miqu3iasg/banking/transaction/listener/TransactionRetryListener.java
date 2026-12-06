package com.miqu3iasg.banking.transaction.listener;

import com.miqu3iasg.banking.shared.exception.TransientExceptionClassifier;
import com.miqu3iasg.banking.shared.observability.RetryMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.retry.RetryCallback;
import org.springframework.retry.RetryContext;
import org.springframework.retry.RetryListener;

/**
 * Logs each failed attempt of a transaction retry template and records lock-retry metrics.
 *
 * <p>Registered on the four lock-retry templates built by {@code RetryConfig} (account, deposit,
 * withdrawal and transfer); the Efí PIX and boleto templates pass no metrics and get no listener.
 * {@code onError} runs after every failed attempt, including the last one that exhausts the budget.
 *
 * <p>The attempt number logged and tagged is {@code RetryContext.getRetryCount() + 1}. The context
 * has already counted the failure that triggered the callback, so with the default three-attempt
 * policy the three failures are labelled {@code 2/3}, {@code 3/3} and {@code 4/3}, and the metric
 * tag {@code retry_attempt} follows the same numbering.
 *
 * <p>{@code TransientExceptionClassifier} decides the branch: retryable failures log a warning
 * labelled "Optimistic-lock conflict" (even when the cause is another transient data-access error)
 * and increment the counter; non-retryable failures, including expected business exceptions such as
 * insufficient funds or account not found, log at error level with the stack trace and are not
 * counted.
 */
@Slf4j
@RequiredArgsConstructor
public class TransactionRetryListener implements RetryListener {

    /** Sink for the lock-retry counter; the template's owning metrics bean. */
    private final RetryMetrics metrics;

    /** Configured attempt budget, used only in the log message. */
    private final int maxAttempts;

    /**
     * Inspects a failed attempt and emits a log line plus, for retryable causes, a metric.
     *
     * <p>Reads {@code action} and {@code accountId} from the retry context attributes set by the
     * calling service; when absent, the action is logged as {@code "-"}. The {@code callback} is
     * unused.
     *
     * @param context the retry context, already carrying the failed attempt count
     * @param callback the callback that failed, unused
     * @param t the failure
     */
    @Override
    public <T, E extends Throwable> void onError(
            RetryContext context, RetryCallback<T, E> callback, Throwable t) {
        int attempt = context.getRetryCount();

        String action = (String) context.getAttribute("action");

        String accountId = (String) context.getAttribute("accountId");

        if (TransientExceptionClassifier.isRetryable(t)) {
            log.warn(
                    "Optimistic-lock conflict: accountId=[{}] action=[{}] (attempt {}/{}), retrying…",
                    accountId,
                    action != null ? action : "-",
                    attempt + 1,
                    maxAttempts,
                    t);

            metrics.recordLockRetry(action != null ? action : "-", attempt + 1);
        } else {
            log.error(
                    "Non-retryable failure: accountId=[{}] action=[{}] (attempt {})",
                    accountId,
                    action != null ? action : "-",
                    attempt + 1,
                    t);
        }
    }
}
