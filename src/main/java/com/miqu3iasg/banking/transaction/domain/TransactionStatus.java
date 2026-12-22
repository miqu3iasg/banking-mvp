package com.miqu3iasg.banking.transaction.domain;

/**
 * Lifecycle status of a financial transaction.
 *
 * <p>The {@code transactions.status} check constraint accepts all four values, but the only writer
 * is {@code Transaction.create}, which stores {@link #COMPLETED} directly. No production flow
 * transitions a transaction to another status, so a persisted row is always {@link #COMPLETED}.
 */
public enum TransactionStatus {
    /**
     * In-flight state kept for schema compatibility. No code persists it: {@code
     * Transaction.create} writes {@link #COMPLETED} immediately.
     */
    PENDING,
    /** Successful transaction; the status of every row written by the service layer. */
    COMPLETED,
    /** Failure state kept for schema compatibility; no code persists it. */
    FAILED,
    /**
     * Reversal state kept for schema compatibility. Nothing sets it, but {@code AuditAction.from}
     * maps it to the {@code REVERSAL} audit action if a row ever carries it.
     */
    REVERSED
}
