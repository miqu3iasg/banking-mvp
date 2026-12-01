package com.miqu3iasg.banking.transaction.service;

/** Operation type for idempotency and audit tracking. */
public enum OperationType {
    DEPOSIT,
    WITHDRAWAL,
    TRANSFER;
}
