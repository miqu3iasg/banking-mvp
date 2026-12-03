package com.miqu3iasg.banking.transaction.domain;

/** Type of financial transaction. */
public enum TransactionType {
    /** The DEBIT. */
    DEBIT,
    /** The CREDIT. */
    CREDIT,
    /** The TRANSFER_DEBIT. */
    TRANSFER_DEBIT,
    /** The TRANSFER_CREDIT. */
    TRANSFER_CREDIT,
    /** The PIX_DEBIT. */
    PIX_DEBIT,
    /** The PIX_CREDIT. */
    PIX_CREDIT,
    /** The BOLETO_PAYMENT. */
    BOLETO_PAYMENT;
}
