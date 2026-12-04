package com.miqu3iasg.banking.shared.audit;

import com.miqu3iasg.banking.transaction.domain.TransactionStatus;
import com.miqu3iasg.banking.transaction.domain.TransactionType;

/**
 * Actions recorded in the shared audit trail.
 *
 * <p>Each constant names what happened rather than which module reported it: {@code CREATE}, {@code
 * UPDATE}, {@code DELETE} and {@code STATUS_CHANGE} come from account lifecycle flows, while the
 * money-movement constants are derived from a transaction by {@link #from}.
 */
public enum AuditAction {
    /** An entity was created. */
    CREATE,
    /** An entity was updated in place. */
    UPDATE,
    /** An entity was deleted. */
    DELETE,
    /** An entity changed status without changing its data. */
    STATUS_CHANGE,
    /** Money was deposited. */
    DEPOSIT,
    /** Money was withdrawn. */
    WITHDRAWAL,
    /** One leg of an account-to-account transfer. */
    TRANSFER,
    /** One leg of a PIX transaction. */
    PIX,
    /** A boleto was paid. */
    BOLETO_PAYMENT,
    /** A transaction was reversed. */
    REVERSAL;

    /**
     * Maps a transaction type and status to an audit action.
     *
     * <p>{@code REVERSED} takes precedence over the type, so a reversed deposit is audited as
     * {@code REVERSAL}. Otherwise the type decides, and both legs of a transfer or PIX map to the
     * same constant. The transaction types are exhaustive, so the switch has no default.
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
