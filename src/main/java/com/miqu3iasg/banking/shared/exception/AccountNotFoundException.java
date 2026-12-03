package com.miqu3iasg.banking.shared.exception;

import com.miqu3iasg.banking.account.exception.AccountFaultCode;
import java.util.Map;
import java.util.UUID;

/**
 * Thrown when a requested account does not exist or is not accessible by the authenticated user.
 *
 * <p>Carries the {@link AccountFaultCode#ACCOUNT_NOT_FOUND} fault code and the account identifier
 * in the exception context.
 *
 * <p>The same exception is raised when the account exists but is not owned by the caller, so a
 * client cannot distinguish "absent" from "not yours" and ownership is not leaked.
 */
public class AccountNotFoundException extends BusinessException {

    /**
     * Constructs an exception for the given account identifier.
     *
     * @param accountId the UUID of the missing account
     */
    public AccountNotFoundException(UUID accountId) {
        super(
                String.format("Account not found: %s", accountId),
                AccountFaultCode.ACCOUNT_NOT_FOUND,
                Map.of("accountId", accountId),
                null);
    }

    /**
     * Constructs an exception for the given account identifier with a cause.
     *
     * @param accountId the UUID of the missing account
     * @param cause the underlying cause, or {@code null}
     */
    public AccountNotFoundException(UUID accountId, Throwable cause) {
        super(
                String.format("Account not found: %s", accountId),
                AccountFaultCode.ACCOUNT_NOT_FOUND,
                Map.of("accountId", accountId),
                cause);
    }
}
