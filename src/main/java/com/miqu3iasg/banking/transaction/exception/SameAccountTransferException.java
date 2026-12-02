package com.miqu3iasg.banking.transaction.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;
import java.util.UUID;
import lombok.Getter;

/**
 * Thrown when a transfer is attempted between the same account.
 *
 * <p>Carries the {@link TransactionFaultCode#SAME_ACCOUNT_TRANSFER} fault code.
 */
@Getter
public class SameAccountTransferException extends BusinessException {

    /** The Account. */
    private final UUID accountId;

    /**
     * Constructs an exception for the given account identifier.
     *
     * @param accountIdValue the accountIdValue.
     */
    public SameAccountTransferException(UUID accountIdValue) {
        super(
                String.format("Cannot transfer to the same account: %s", accountIdValue),
                TransactionFaultCode.SAME_ACCOUNT_TRANSFER,
                Map.of("accountId", accountIdValue),
                null);
        this.accountId = accountIdValue;
    }
}
