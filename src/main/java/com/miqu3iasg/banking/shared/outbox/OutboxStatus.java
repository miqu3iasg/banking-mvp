package com.miqu3iasg.banking.shared.outbox;

/** Delivery status of an outbox event. */
public enum OutboxStatus {
    /** The PENDING. */
    PENDING,
    /** The PROCESSED. */
    PROCESSED,
    /** The FAILED. */
    FAILED;
}
