package com.miqu3iasg.banking.transaction.domain;

/**
 * Type of a ledger row, stored as its name in {@code transactions.type}.
 *
 * <p>The Flyway check constraint on that column accepts exactly these four names. A PIX or boleto
 * receipt is stored as {@link #CREDIT}, so it is indistinguishable from a deposit in the ledger.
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
    TRANSFER_CREDIT;
}
