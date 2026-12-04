package com.miqu3iasg.banking.account.domain;

/**
 * Lifecycle actions that can be applied to an account.
 *
 * <p>Each constant implements {@link #apply(Account)} to mutate the account state. Used by {@code
 * AccountStateTransitions} to execute status transitions.
 *
 * <p>Transition matrix, enforced by {@link Account#block()}, {@link Account#unblock()} and {@link
 * Account#close()}:
 *
 * <ul>
 *   <li>{@code BLOCK_ACCOUNT_USAGE}: {@code ACTIVE -> BLOCKED};
 *   <li>{@code UNBLOCK_ACCOUNT_USAGE}: {@code BLOCKED -> ACTIVE};
 *   <li>{@code CLOSE_ACCOUNT}: {@code ACTIVE -> CLOSED}, only with a zero balance.
 * </ul>
 *
 * <p>Any other combination throws and leaves the account unchanged. {@code CLOSED} is terminal.
 */
public enum AccountAction {

    /**
     * Moves an {@code ACTIVE} account to {@code BLOCKED}; rejected from {@code BLOCKED} or {@code
     * CLOSED}.
     */
    BLOCK_ACCOUNT_USAGE {
        @Override
        public void apply(Account account) {
            account.block();
        }
    },

    /** Moves a {@code BLOCKED} account back to {@code ACTIVE}; rejected from any other status. */
    UNBLOCK_ACCOUNT_USAGE {
        @Override
        public void apply(Account account) {
            account.unblock();
        }
    },

    /** Moves an {@code ACTIVE} account with a zero balance to the terminal {@code CLOSED} state. */
    CLOSE_ACCOUNT {
        @Override
        public void apply(Account account) {
            account.close();
        }
    };

    /**
     * Applies this action to the given account.
     *
     * <p>Delegates to the corresponding method on {@link Account}, which performs the validation.
     *
     * @param account the account to mutate, never {@code null}
     * @throws com.miqu3iasg.banking.shared.exception.BusinessException if the transition is not
     *     allowed from the current status
     */
    public abstract void apply(Account account);
}
