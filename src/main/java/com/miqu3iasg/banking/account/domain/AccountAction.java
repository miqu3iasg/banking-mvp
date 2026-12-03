package com.miqu3iasg.banking.account.domain;

/**
 * Lifecycle actions that can be applied to an account.
 *
 * <p>Each enum constant implements {@link #apply(Account)} to mutate the account state. Used by
 * {@link AccountStateTransitions} to execute status transitions.
 */
public enum AccountAction {

    /** Blocks account usage. */
    BLOCK_ACCOUNT_USAGE {
        @Override
        public void apply(Account account) {
            account.block();
        }
    },

    /** Unblocks account usage. */
    UNBLOCK_ACCOUNT_USAGE {
        @Override
        public void apply(Account account) {
            account.unblock();
        }
    },

    /** Closes the account. */
    CLOSE_ACCOUNT {
        @Override
        public void apply(Account account) {
            account.close();
        }
    };

    /**
     * Applies this action to the given account.
     *
     * @param account the account to mutate, never {@code null}
     */
    public abstract void apply(Account account);
}
