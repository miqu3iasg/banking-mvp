package com.miqu3iasg.banking.transaction.domain;

/**
 * Type of a ledger row, stored as its name in {@code transactions.type}.
 *
 * <p>The Flyway check constraint on that column accepts {@code DEBIT}, {@code CREDIT}, {@code
 * TRANSFER_DEBIT}, {@code TRANSFER_CREDIT}, {@code PIX} and {@code BOLETO}. The last two do not
 * correspond to any constant here, and {@link #PIX_DEBIT}, {@link #PIX_CREDIT} and {@link
 * #BOLETO_PAYMENT} have no producer, so persisting them would violate the constraint.
 */
public enum TransactionType {
    /** Withdrawal: one account debited ({@code WithdrawalService}). */
    DEBIT,
    /**
     * One account credited: {@code DepositService}, the PIX payment webhook and the boleto payment
     * webhook all create rows of this type, so a PIX or boleto receipt is indistinguishable from a
     * deposit in the ledger.
     */
    CREDIT,
    /** Debit leg of a transfer; the origin row, and the leg returned to the client. */
    TRANSFER_DEBIT,
    /** Credit leg of a transfer; the destination row, sharing the debit leg's key and reference. */
    TRANSFER_CREDIT,
    /** PIX debit. No code path creates a row of this type. */
    PIX_DEBIT,
    /** PIX credit. No code path creates a row of this type. */
    PIX_CREDIT,
    /** Boleto payment. No code path creates a row of this type. */
    BOLETO_PAYMENT;
}
