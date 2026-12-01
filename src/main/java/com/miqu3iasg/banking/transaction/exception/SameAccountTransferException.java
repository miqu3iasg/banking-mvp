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
     * @param accountId the account identifier
     */
    public SameAccountTransferException(UUID accountId) {
        super(
                String.format("Cannot transfer to the same account: %s", accountId),
                TransactionFaultCode.SAME_ACCOUNT_TRANSFER,
                Map.of("accountId", accountId),
                null);
        this.accountId = accountId;
    }
}
