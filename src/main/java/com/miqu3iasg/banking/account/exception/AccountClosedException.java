package com.miqu3iasg.banking.account.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;
import lombok.Getter;

/**
 * Thrown when an operation requires an operable account but the account is closed.
 *
 * <p>Carries the {@link AccountFaultCode#ACCOUNT_CLOSED} fault code.
 */
@Getter
public class AccountClosedException extends BusinessException {

    /** The Status. */
    private final String status;

    /**
     * Constructs an exception for the given account number and status.
     *
     * @param accountNumber the account number
     * @param statusValue the statusValue.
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
