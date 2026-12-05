package com.miqu3iasg.banking.account.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;
import lombok.Getter;

/**
 * Thrown when an operation is attempted on a closed account whose status must be reported as
 * closed.
 *
 * <p>Carries the {@link AccountFaultCode#ACCOUNT_CLOSED} fault code (HTTP 422) and the status in
 * the context.
 *
 * <p>Only {@code Account.block()} throws it. The other guards route a closed account through {@link
 * AccountBlockedException} (HTTP 403) instead, because they check for {@code ACTIVE} first.
 */
@Getter
public class AccountClosedException extends BusinessException {

    /** Status of the account when the guard failed; expected to be {@code CLOSED}. */
    private final String status;

    /**
     * Constructs an exception for the given account number and status.
     *
     * @param accountNumber the account number
     * @param statusValue the status at failure time, stored both in the context and in the
     *     generated {@code getStatus()}
     */
    public AccountClosedException(String accountNumber, String statusValue) {
        super(
                String.format("Account %s is closed", accountNumber),
                AccountFaultCode.ACCOUNT_CLOSED,
                Map.of(
                        "accountNumber", accountNumber,
                        "status", statusValue),
                null);
        this.status = statusValue;
    }
}
