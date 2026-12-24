package com.miqu3iasg.banking.account.domain;

import lombok.Getter;

/**
 * Type of bank account, with a human-readable description.
 *
 * <p>Both current types use BRL: {@code Money.defaultCurrencyForAccountType} maps every constant to
 * it, so opening an account never requires a currency. The description is display text, not part of
 * the persisted identity.
 */
@Getter
public enum AccountType {
    /** Checking account ({@code Conta Corrente}). */
    CHECKING("Checking Account"),
    /** Savings account ({@code Conta Poupança}). */
    SAVINGS("Savings Account");

    /** Display label for the account type. */
    private final String description;

    /**
     * Constructs an account type.
     *
     * @param descriptionValue the display label
     */
    AccountType(String descriptionValue) {
        this.description = descriptionValue;
    }
}
