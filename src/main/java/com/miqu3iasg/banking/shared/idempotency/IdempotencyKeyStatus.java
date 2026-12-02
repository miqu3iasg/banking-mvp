package com.miqu3iasg.banking.shared.idempotency;

/** Lifecycle status of an idempotency key. */
public enum IdempotencyKeyStatus {
    /** The PENDING. */
    PENDING,
    /** The COMPLETED. */
    COMPLETED
}
