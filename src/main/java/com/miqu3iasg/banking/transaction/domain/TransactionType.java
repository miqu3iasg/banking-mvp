package com.miqu3iasg.banking.transaction.domain;

/** Type of financial transaction. */
public enum TransactionType {
    DEBIT,
    CREDIT,
    TRANSFER_DEBIT,
    TRANSFER_CREDIT,
    PIX_DEBIT,
    PIX_CREDIT,
    BOLETO_PAYMENT;
}
