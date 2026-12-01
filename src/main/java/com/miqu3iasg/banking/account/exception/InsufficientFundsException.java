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
     * @param accountId the account identifier
     * @param required the amount required for the operation
     * @param available the currently available amount
     */
    public InsufficientFundsException(String accountId, Money required, Money available) {
        super(
                AccountFaultCode.INSUFFICIENT_FUNDS.getDefaultMessage(),
                AccountFaultCode.INSUFFICIENT_FUNDS,
                Map.of(
                        "accountId", accountId,
                        "required", required,
                        "available", available,
                        "shortfall", required.subtract(available)),
                null);
        this.accountId = accountId;
        this.required = required;
        this.available = available;
    }
}
