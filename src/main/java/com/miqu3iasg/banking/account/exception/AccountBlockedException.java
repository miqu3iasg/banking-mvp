package com.miqu3iasg.banking.account.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;
import lombok.Getter;

/**
 * Thrown when an operation requires an active account but the account is blocked.
 *
 * <p>Carries the {@link AccountFaultCode#ACCOUNT_BLOCKED} fault code.
 */
@Getter
public class AccountBlockedException extends BusinessException {

    /** The Status. */
    private final String status;

    /**
     * Constructs an exception for the given account number and status.
     *
     * @param accountNumber the account number
     * @param statusValue the statusValue.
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
