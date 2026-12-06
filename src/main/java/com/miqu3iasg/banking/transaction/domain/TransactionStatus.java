package com.miqu3iasg.banking.transaction.domain;

/**
 * Lifecycle status of a financial transaction.
 *
 * <p>The {@code transactions.status} check constraint accepts all four values, but the only writer
 * is {@code Transaction.create}, which stores {@link #COMPLETED} directly. {@link #PENDING}, {@link
 * #FAILED} and {@link #REVERSED} are reachable only through {@code complete()}, {@code fail()} and
 * a reversal that does not exist yet, and none of those methods has a production caller. A
 * transaction therefore never changes status after it is persisted.
 */
public enum TransactionStatus {
    /**
     * In-flight state in the model. No code persists it: {@code Transaction.create} writes {@link
     * #COMPLETED} immediately.
     */
    PENDING,
    /** Successful transaction; the status of every row written by the service layer. */
    COMPLETED,
    /** Failure state settable only from {@link #PENDING} through {@code Transaction.fail()}. */
    FAILED,
    /**
     * Reversal state. Nothing sets it, but {@code AuditAction.from} maps it to the {@code REVERSAL}
     * audit action if a row ever carries it.
     */
    REVERSED
}
