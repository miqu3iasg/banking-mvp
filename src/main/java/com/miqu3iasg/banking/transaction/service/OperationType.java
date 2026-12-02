package com.miqu3iasg.banking.transaction.service;

/** Operation type for idempotency and audit tracking. */
public enum OperationType {
    /** The DEPOSIT. */
    DEPOSIT,
    /** The WITHDRAWAL. */
    WITHDRAWAL,
    /** The TRANSFER. */
    TRANSFER;
}
