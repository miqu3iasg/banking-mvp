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
 * <p>Returns the account identifier, number, type, status, holder details, balance, currency and
 * creation timestamp. The balance is the raw numeric amount plus the ISO 4217 code as a separate
 * field, so a client must pair them.
 *
 * <p>The document number is returned in full, unmasked, and the holder name and e-mail are personal
 * data: every field here is visible to the owning user only.
 *
 * <p>The type is a plain record, not a HATEOAS resource: despite the {@code _links} block in the
 * controller examples, no links are serialised.
 *
 * @param id the account identifier
 * @param accountNumber the eight-digit account number, zero-padded
 * @param type the account type
 * @param status the current lifecycle status
 * @param holderName the account holder name
 * @param documentNumber the holder CPF or CNPJ, unmasked
 * @param email the account holder e-mail
 * @param balance the current balance amount, with the scale stored by the database
 * @param currency the ISO 4217 currency code of {@code balance} ({@code BRL} for both types)
 * @param createdAt the instant the account was persisted, taken from the audit columns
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
     * <p>Copies the current field values; later entity changes are not reflected. Fails with {@link
     * NullPointerException} for {@code null}, and with a {@code NullPointerException} when a
     * required field (for example {@code balance}) is unset.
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
