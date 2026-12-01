package com.miqu3iasg.banking.transaction.domain;

/** Lifecycle status of a financial transaction. */
public enum TransactionStatus {
    PENDING,
    COMPLETED,
    FAILED,
    REVERSED
}
