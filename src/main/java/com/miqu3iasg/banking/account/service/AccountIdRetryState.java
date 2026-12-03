package com.miqu3iasg.banking.account.service;

import com.miqu3iasg.banking.shared.exception.TransientExceptionClassifier;
import java.util.UUID;
import org.springframework.retry.RetryState;

/**
 * Retry state keyed by account ID for transfer/deposit/withdrawal retry operations.
 *
 * <p>Ensures that retry state is scoped per account, preventing cross-account interference during
 * lock contention retries.
 */
public class AccountIdRetryState implements RetryState {

    /** The Account. */
    private final UUID accountId;

    /**
     * Constructs an AccountIdRetryState for the given account ID.
     *
     * @param accountIdValue the accountIdValue.
     */
    public AccountIdRetryState(UUID accountIdValue) {
        this.accountId = accountIdValue;
    }

    @Override
    public Object getKey() {
        return "account-retry:" + accountId.toString();
    }

    @Override
    public boolean isForceRefresh() {
        return false;
    }

    @Override
    public boolean rollbackFor(Throwable exception) {
        return !TransientExceptionClassifier.isRetryable(exception);
    }
}
