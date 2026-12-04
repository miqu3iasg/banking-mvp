package com.miqu3iasg.banking.shared.outbox;

/**
 * Delivery status of an outbox event.
 *
 * <p>{@link #PENDING} is the only state the processor selects; the other two are terminal and never
 * reconsidered.
 */
public enum OutboxStatus {
    /** Awaiting dispatch or awaiting a retry after a recorded failed attempt. */
    PENDING,
    /** Dispatched successfully; the event is kept for audit and later cleanup. */
    PROCESSED,
    /** Attempts exhausted without success; the processor stops selecting it. */
    FAILED;
}
