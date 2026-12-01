package com.miqu3iasg.banking.account.api.dto;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.domain.AccountStatus;
import com.miqu3iasg.banking.account.domain.AccountType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Response DTO for account queries and mutations.
 *
 * <p>Exposes the account identifier, number, type, status, holder details, balance, currency, and
 * creation timestamp.
 *
 * @param id the account identifier
 * @param accountNumber the account number
 * @param type the account type
 * @param status the account status
 * @param holderName the account holder name
 * @param documentNumber the document number (CPF/CNPJ)
 * @param email the account holder email
 * @param balance the current balance amount
 * @param currency the currency code
 * @param createdAt the account creation timestamp
 */
public record AccountResponse(
        UUID id,
        String accountNumber,
        AccountType type,
        AccountStatus status,
        String holderName,
        String documentNumber,
        String email,
        BigDecimal balance,
        String currency,
        Instant createdAt) {

    /**
     * Creates an {@link AccountResponse} from an {@link Account} entity.
     *
     * @param account the account entity, never {@code null}
     * @return a new {@link AccountResponse}
     */
    public static AccountResponse from(Account account) {
        Objects.requireNonNull(account, "Account must not be null");

        return new AccountResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getType(),
                account.getStatus(),
                account.getHolderName(),
                account.getDocumentNumber(),
                account.getEmail(),
                account.getBalance().amount(),
                account.getBalance().currency().getCurrencyCode(),
                account.getCreatedAt());
    }
}
