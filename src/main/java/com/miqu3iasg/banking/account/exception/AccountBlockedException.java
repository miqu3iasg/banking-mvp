package com.miqu3iasg.banking.account.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;
import lombok.Getter;

/**
 * Thrown when an operation requires an {@code ACTIVE} account and the account is not active.
 *
 * <p>Carries the {@link AccountFaultCode#ACCOUNT_BLOCKED} fault code (HTTP 403) and the status at
 * failure time in the context.
 *
 * <p>Despite the name, {@code Account.requireActive()} also uses this exception for a {@code
 * CLOSED} account, so closing an already closed account reports "is blocked" with code {@code
 * BANKING_ACC_021} rather than the {@code ACCOUNT_CLOSED} code.
 */
@Getter
public class AccountBlockedException extends BusinessException {

    /**
     * Status of the account when the guard failed, for example {@code BLOCKED} or {@code CLOSED}.
     */
    private final String status;

    /**
     * Constructs an exception for the given account number and status.
     *
     * @param accountNumber the account number
     * @param statusValue the status at failure time, stored both in the context and in the
     *     generated {@code getStatus()}
     */
    public AccountBlockedException(String accountNumber, String statusValue) {
        super(
                String.format("Account %s is blocked", accountNumber),
                AccountFaultCode.ACCOUNT_BLOCKED,
                Map.of(
                        "accountNumber", accountNumber,
                        "status", statusValue),
                null);
        this.status = statusValue;
    }
}
