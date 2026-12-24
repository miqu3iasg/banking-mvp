package com.miqu3iasg.banking.transaction.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;
import java.util.UUID;
import lombok.Getter;

/**
 * Rejection of a transfer whose origin and destination are the same account.
 *
 * <p>Raised by {@code Transaction.transfer}, after the service has already debited and credited the
 * same managed entity; the attempt is rolled back, so no ledger row is written and the balance is
 * unchanged. The fault code is {@link TransactionFaultCode#SAME_ACCOUNT_TRANSFER}, which the
 * exception handler maps to {@code 400}.
 */
@Getter
public class SameAccountTransferException extends BusinessException {

    /** The repeated account id, also sent to the client as the {@code accountId} detail. */
    private final UUID accountId;

    /**
     * Creates the rejection for a self-transfer.
     *
     * <p>The message embeds the id and the context carries it under {@code accountId}; there is no
     * cause.
     *
     * @param accountIdValue the origin, which is also the destination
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
