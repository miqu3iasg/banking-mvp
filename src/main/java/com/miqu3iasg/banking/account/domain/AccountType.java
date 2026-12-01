package com.miqu3iasg.banking.account.domain;

import lombok.Getter;

/** Type of bank account, with a human-readable description. */
@Getter
public enum AccountType {
    CHECKING("Checking Account"),
    SAVINGS("Savings Account");

    /** The Description. */
    private final String description;

    AccountType(String description) {
        this.description = description;
    }
}
