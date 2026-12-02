package com.miqu3iasg.banking.account.exception;

import com.miqu3iasg.banking.shared.domain.Money;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;
import lombok.Getter;

/**
 * Thrown when a debit or transfer would exceed the available balance.
 *
 * <p>Carries the {@link AccountFaultCode#INSUFFICIENT_FUNDS} fault code with the account ID,
 * required amount, available amount, and shortfall in context.
 */
@Getter
public class InsufficientFundsException extends BusinessException {

    /** The Account. */
    private final String accountId;

    /** The Available. */
    private final Money available;

    /** The Required. */
    private final Money required;

    /**
     * Constructs an exception for insufficient funds.
     *
     * @param accountIdValue the accountIdValue.
     * @param requiredValue the requiredValue.
     * @param availableValue the availableValue.
     */
    public InsufficientFundsException(
            String accountIdValue, Money requiredValue, Money availableValue) {
        super(
                AccountFaultCode.INSUFFICIENT_FUNDS.getDefaultMessage(),
                AccountFaultCode.INSUFFICIENT_FUNDS,
                Map.of(
                        "accountId", accountIdValue,
                        "required", requiredValue,
                        "available", availableValue,
                        "shortfall", requiredValue.subtract(availableValue)),
                null);
        this.accountId = accountIdValue;
        this.required = requiredValue;
        this.available = availableValue;
    }
}
