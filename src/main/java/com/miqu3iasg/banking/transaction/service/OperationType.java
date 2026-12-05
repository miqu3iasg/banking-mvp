package com.miqu3iasg.banking.transaction.service;

/**
 * Kind of money movement, used as the operation label for idempotency, audit and metrics.
 *
 * <p>{@link #name()} is stored verbatim in {@code idempotency_keys.operation_type} and used as the
 * {@code type} metric tag. It is <em>not</em> part of the idempotency uniqueness rule: the unique
 * constraint is on the key alone, so the same key presented for a different operation returns the
 * first operation's cached response instead of being treated as a new request. Callers that need
 * isolation must namespace the key themselves; the integration tests use a {@code "deposit:"} style
 * prefix, the HTTP layer does not.
 */
public enum OperationType {
    /** Credit into a single account ({@code DepositService}). */
    DEPOSIT,
    /** Debit from a single account ({@code WithdrawalService}). */
    WITHDRAWAL,
    /** Debit and credit across two accounts ({@code TransferService}). */
    TRANSFER;
}
