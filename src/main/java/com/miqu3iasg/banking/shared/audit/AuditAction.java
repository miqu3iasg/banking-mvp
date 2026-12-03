package com.miqu3iasg.banking.shared.audit;

import com.miqu3iasg.banking.transaction.domain.TransactionStatus;
import com.miqu3iasg.banking.transaction.domain.TransactionType;

/**
 * Enumeration of auditable actions performed on domain entities.
 *
 * <p>Provides a mapping from transaction type and status to the corresponding audit action.
 */
public enum AuditAction {
    /** The CREATE. */
    CREATE,
    /** The UPDATE. */
    UPDATE,
    /** The DELETE. */
    DELETE,
    /** The STATUS_CHANGE. */
    STATUS_CHANGE,
    /** The DEPOSIT. */
    DEPOSIT,
    /** The WITHDRAWAL. */
    WITHDRAWAL,
    /** The TRANSFER. */
    TRANSFER,
    /** The PIX. */
    PIX,
    /** The BOLETO_PAYMENT. */
    BOLETO_PAYMENT,
    /** The REVERSAL. */
    REVERSAL;

    /**
     * Maps a transaction type and status to an audit action.
     *
     * @param type the transaction type
     * @param status the transaction status
     * @return the corresponding audit action
     */
    public static AuditAction from(TransactionType type, TransactionStatus status) {
        if (status == TransactionStatus.REVERSED) {
            return REVERSAL;
        }

        return switch (type) {
            case CREDIT -> DEPOSIT;

            case DEBIT -> WITHDRAWAL;

            case TRANSFER_DEBIT, TRANSFER_CREDIT -> TRANSFER;

            case PIX_DEBIT, PIX_CREDIT -> PIX;

            case BOLETO_PAYMENT -> BOLETO_PAYMENT;
        };
    }
}
