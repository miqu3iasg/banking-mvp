package com.miqu3iasg.banking.account.domain;

/**
 * Lifecycle status of a bank account.
 *
 * <p>{@code ACTIVE} accounts can transact and be blocked or closed. {@code BLOCKED} accounts cannot
 * transact and can only be unblocked. {@code CLOSED} is terminal and has no outgoing transition.
 */
public enum AccountStatus {
    /** Usable for deposits, withdrawals, transfers and PIX. */
    ACTIVE,
    /** Temporarily unusable; can be returned to {@code ACTIVE} by an unblock. */
    BLOCKED,
    /** Permanently unusable; cannot be reopened. */
    CLOSED
}
