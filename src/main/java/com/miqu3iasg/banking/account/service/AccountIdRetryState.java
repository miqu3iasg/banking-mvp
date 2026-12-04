package com.miqu3iasg.banking.account.service;

import com.miqu3iasg.banking.shared.exception.TransientExceptionClassifier;
import java.util.UUID;
import org.springframework.retry.RetryState;

/**
 * Retry state keyed by account ID for transfer/deposit/withdrawal retry operations.
 *
 * <p>The key scopes retry state and statistics per account, so concurrent operations on different
 * accounts do not pollute each other's retry accounting. The state is stateless beyond the ID.
 */
public class AccountIdRetryState implements RetryState {

    /** Account whose operations share this retry state. */
    private final UUID accountId;

    /**
     * Constructs an AccountIdRetryState for the given account ID.
     *
     * @param accountIdValue the account identifier, never {@code null}
     */
    public AccountIdRetryState(UUID accountIdValue) {
        this.accountId = accountIdValue;
    }

    /**
     * Returns the retry-state key.
     *
     * @return {@code account-retry:<id>}
     */
    @Override
    public Object getKey() {
        return "account-retry:" + accountId.toString();
    }

    /**
     * Retry state is never force-refreshed.
     *
     * @return always {@code false}
     */
    @Override
    public boolean isForceRefresh() {
        return false;
    }

    /**
     * Decides whether the failed attempt must be rolled back.
     *
     * <p>Transient failures keep the transaction state (the retry restarts it), while permanent
     * failures return {@code true} so the transaction rolls back.
     *
     * @param exception the failure raised by the attempt
     * @return {@code true} when the exception is not retryable
     */
    @Override
    public boolean rollbackFor(Throwable exception) {
        return !TransientExceptionClassifier.isRetryable(exception);
    }
}
