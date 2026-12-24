package com.miqu3iasg.banking.account.exception;

import com.miqu3iasg.banking.shared.domain.Money;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;
import lombok.Getter;

/**
 * Thrown when a debit or transfer would exceed the available balance.
 *
 * <p>Carries the {@link AccountFaultCode#INSUFFICIENT_FUNDS} fault code (HTTP 422) with the account
 * ID, required amount, available amount and shortfall in the context. The shortfall is computed as
 * {@code required - available}; both amounts must share a currency or {@code Money.subtract} fails.
 *
 * <p>{@code Account} builds the account ID with {@code getId().toString()}, so this exception is
 * only raised for a persisted account.
 */
@Getter
public class InsufficientFundsException extends BusinessException {

    /** Identifier of the account that lacks funds, as a string. */
    private final String accountId;

    /** Balance available at the time of the failed operation. */
    private final Money available;

    /** Amount the operation tried to move. */
    private final Money required;

    /**
     * Constructs an exception for insufficient funds.
     *
     * <p>Does not check that the two amounts share a currency; a mismatch surfaces later, from the
     * shortfall computation.
     *
     * @param accountIdValue the account identifier
     * @param requiredValue the amount the operation tried to move
     * @param availableValue the balance available at that moment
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
