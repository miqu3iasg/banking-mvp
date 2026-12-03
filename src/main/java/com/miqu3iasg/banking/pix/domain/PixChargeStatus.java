package com.miqu3iasg.banking.pix.domain;

/** Lifecycle status of a PIX charge. */
public enum PixChargeStatus {
    /** The PENDING. */
    PENDING,
    /** The PAID. */
    PAID,
    /** The CANCELLED. */
    CANCELLED,
    /** The EXPIRED. */
    EXPIRED;

    /**
     * Checks whether this status can transition to the given target status.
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
     * Checks whether this status is PAID.
     *
     * @return {@code true} if the charge is paid
     */
    public boolean isPaid() {
        return this == PAID;
    }
}
