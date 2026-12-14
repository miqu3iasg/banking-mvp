package com.miqu3iasg.banking.pix.domain;

/**
 * Lifecycle status of a PIX charge.
 *
 * <p>The only allowed transitions are {@code PENDING} to {@code PAID}, {@code CANCELLED} or {@code
 * EXPIRED}. {@code PAID}, {@code CANCELLED} and {@code EXPIRED} are terminal: once reached, no
 * further transition is accepted.
 */
public enum PixChargeStatus {
    /** Awaiting payment; the only status from which a transition is allowed. */
    PENDING,
    /** Payment settled and credited to the account; terminal. */
    PAID,
    /** Cancelled by the account owner before payment; terminal. */
    CANCELLED,
    /**
     * Lifetime elapsed without payment; terminal. Set by the expiration scheduler for pending
     * charges whose expiry instant has passed.
     */
    EXPIRED;

    /**
     * Checks whether this status can transition to the given target status.
     *
     * <p>Implements the transition matrix stated on the enum: only {@code PENDING} has outgoing
     * transitions, and a status never transitions to itself.
     *
     * @param next the target status
     * @return {@code true} if the transition is valid
     */
    public boolean canTransitionTo(PixChargeStatus next) {
        return switch (this) {
            case PENDING -> next == PAID || next == CANCELLED || next == EXPIRED;

            case PAID, CANCELLED, EXPIRED -> false;
        };
    }

    /**
     * Checks whether this status is {@code PAID}.
     *
     * @return {@code true} if the charge is paid
     */
    public boolean isPaid() {
        return this == PAID;
    }
}
