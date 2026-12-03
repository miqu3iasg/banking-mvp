package com.miqu3iasg.banking.transaction.domain;

/** Lifecycle status of a financial transaction. */
public enum TransactionStatus {
    /** The PENDING. */
    PENDING,
    /** The COMPLETED. */
    COMPLETED,
    /** The FAILED. */
    FAILED,
    /** The REVERSED. */
    REVERSED
}
