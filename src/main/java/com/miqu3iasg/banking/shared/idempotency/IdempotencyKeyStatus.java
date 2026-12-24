package com.miqu3iasg.banking.shared.idempotency;

/**
 * Lifecycle status of an idempotency key.
 *
 * <p>Only two states exist. A failed operation deletes its pending row instead of recording a
 * failure state, so a retry can claim the key again.
 */
public enum IdempotencyKeyStatus {
    /** Claimed by one request; the response has not been stored yet, so replays must wait. */
    PENDING,
    /** Response stored and replayable until the key expires. */
    COMPLETED
}
