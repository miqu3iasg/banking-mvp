package com.miqu3iasg.banking.account.domain;

import com.miqu3iasg.banking.account.exception.AccountBlockedException;
import com.miqu3iasg.banking.account.exception.AccountClosedException;
import com.miqu3iasg.banking.account.exception.AccountFaultCode;
import com.miqu3iasg.banking.account.exception.InsufficientFundsException;
import com.miqu3iasg.banking.shared.domain.AuditableEntity;
import com.miqu3iasg.banking.shared.domain.Money;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Entity representing a bank account in the {@code accounts} table.
 *
 * <p>Encapsulates the account lifecycle: opening, crediting, debiting, blocking, unblocking, and
 * closing. Every transition is validated before mutation, so an illegal transition leaves the
 * entity untouched.
 *
 * <p>The status graph is {@code ACTIVE <-> BLOCKED} plus {@code ACTIVE -> CLOSED}; {@code CLOSED}
 * is terminal. Closing additionally requires a zero balance.
 *
 * <p>Extends {@link AuditableEntity} for the audit columns ({@code id}, {@code createdAt}, {@code
 * updatedAt}, {@code createdBy}, {@code updatedBy}, {@code version}). The {@code version} field
 * supports optimistic locking; callers that mutate the account must persist it through a repository
 * with version checking.
 */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "accounts",
        indexes = {
            @Index(name = "idx_accounts_document", columnList = "document_number"),
            @Index(name = "idx_accounts_status", columnList = "status"),
            @Index(name = "idx_accounts_number", columnList = "account_number", unique = true)
        })
public class Account extends AuditableEntity {
    /** Eight-digit account number, unique across all accounts. */
    @Column(name = "account_number", nullable = false, unique = true, length = 8)
    private String accountNumber;

    /** Account product type; it also decides the default currency. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountType type;

    /** Current lifecycle status. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status;

    /** Current balance, stored as a numeric amount plus a three-letter currency code. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(
                name = "amount",
                column = @Column(name = "balance", nullable = false, precision = 19, scale = 4)),
        @AttributeOverride(
                name = "currency",
                column = @Column(name = "currency_code", nullable = false, length = 3))
    })
    private Money balance;

    /** Name of the account holder, as supplied at opening. */
    @Column(name = "holder_name", nullable = false)
    private String holderName;

    /** CPF or CNPJ of the holder, stored as supplied after validation. */
    @Column(name = "document_number", nullable = false, length = 18)
    private String documentNumber;

    /** Contact e-mail of the holder. */
    @Column(name = "email", nullable = false)
    private String email;

    /**
     * Opens a new account with the given details.
     *
     * <p>Validates the arguments, initialises the account in {@code ACTIVE} status with a zero
     * balance in the currency implied by the type, and returns an unpersisted instance. The account
     * number is not generated here; the caller supplies it.
     *
     * @param accountNumber the account number, non-blank
     * @param type the account type, non-null
     * @param holderName the account holder name, non-blank
     * @param documentNumber the document number (CPF/CNPJ), non-blank
     * @param email the account holder email, non-blank
     * @return a new {@link Account} instance, not yet persisted
     * @throws IllegalArgumentException if any argument is missing or blank
     */
    public static Account open(
            String accountNumber,
            AccountType type,
            String holderName,
            String documentNumber,
            String email) {
        validateOpeningArgs(accountNumber, type, holderName, documentNumber, email);

        Account account = new Account();
        account.accountNumber = accountNumber;
        account.type = type;
        account.holderName = holderName;
        account.documentNumber = documentNumber;
        account.email = email;
        account.status = AccountStatus.ACTIVE;
        account.balance = Money.zero(Money.defaultCurrencyForAccountType(type));
        return account;
    }

    /**
     * Credits the given amount to this account.
     *
     * <p>The account must be {@code ACTIVE} and the amount strictly positive. The currency is taken
     * from the amount, so a mismatched currency is rejected by {@link Money#add(Money)} rather than
     * converted.
     *
     * @param amount the amount to credit, never {@code null}
     * @throws AccountBlockedException if the account is not {@code ACTIVE} (including {@code
     *     CLOSED})
     * @throws IllegalArgumentException if the amount is null or not positive
     */
    public void credit(Money amount) {
        requireActive();
        requirePositiveAmount(amount);
        this.balance = this.balance.add(amount);
    }

    /**
     * Debits the given amount from this account.
     *
     * <p>The account must be {@code ACTIVE}, the amount strictly positive, and the balance
     * sufficient. The balance is never allowed to go negative.
     *
     * @param amount the amount to debit, never {@code null}
     * @throws AccountBlockedException if the account is not {@code ACTIVE} (including {@code
     *     CLOSED})
     * @throws IllegalArgumentException if the amount is null or not positive
     * @throws InsufficientFundsException if the balance is lower than the amount
     */
    public void debit(Money amount) {
        requireActive();
        requirePositiveAmount(amount);
        requireSufficientFunds(amount);
        this.balance = this.balance.subtract(amount);
    }

    /**
     * Blocks this account, preventing further transactions.
     *
     * <p>Allowed only from {@code ACTIVE}: blocking an already blocked account is rejected, and a
     * closed account cannot be blocked.
     *
     * @throws AccountBlockedException if the account is already blocked or closed
     */
    public void block() {
        requiredNotBlocked();
        requireNotClosed();
        this.status = AccountStatus.BLOCKED;
    }

    /**
     * Unblocks this account, restoring transaction capabilities.
     *
     * <p>Allowed only from {@code BLOCKED} and always returns the account to {@code ACTIVE}. A
     * closed account cannot be unblocked because its status is not {@code BLOCKED}.
     *
     * @throws BusinessException with {@code ACCOUNT_NOT_BLOCKED} if the account is not blocked
     */
    public void unblock() {
        requireBlocked();
        this.status = AccountStatus.ACTIVE;
    }

    /**
     * Closes this account permanently.
     *
     * <p>Allowed only from {@code ACTIVE} with a zero balance. Closed accounts cannot be reopened.
     * The balance check rejects a positive balance only, so a hypothetical negative balance would
     * not block closing.
     *
     * @throws AccountBlockedException if the account is not {@code ACTIVE}
     * @throws BusinessException with {@code ACCOUNT_HAS_POSITIVE_BALANCE} if the balance is
     *     positive
     */
    public void close() {
        requireActive();
        requireZeroBalance();
        this.status = AccountStatus.CLOSED;
    }

    /**
     * Tells whether the account is {@code ACTIVE} and therefore usable for transactions.
     *
     * @return {@code true} if the status is {@code ACTIVE}
     */
    public boolean isActive() {
        return this.status == AccountStatus.ACTIVE;
    }

    /**
     * Tells whether the account is permanently {@code CLOSED}.
     *
     * @return {@code true} if the status is {@code CLOSED}
     */
    public boolean isClosed() {
        return this.status == AccountStatus.CLOSED;
    }

    /**
     * Tells whether the account is temporarily {@code BLOCKED}.
     *
     * @return {@code true} if the status is {@code BLOCKED}
     */
    public boolean isBlocked() {
        return this.status == AccountStatus.BLOCKED;
    }

    /**
     * True when this account was created by the given authenticated principal. Handles {@code null}
     * createdBy (legacy / system-created rows) without throwing NPE.
     *
     * @param userId the authenticated principal UUID
     * @return {@code true} if created by this user
     */
    public boolean isOwnedBy(UUID userId) {
        return getCreatedBy() != null && getCreatedBy().equals(userId);
    }

    /**
     * Requires the account to be {@code ACTIVE}.
     *
     * <p>Uses {@link AccountBlockedException} for both {@code BLOCKED} and {@code CLOSED}, so a
     * closed account reports a blocking reason rather than a closing one. Callers that need to
     * distinguish the two must check {@link #isClosed()} first.
     *
     * @throws AccountBlockedException if the account is not active
     */
    private void requireActive() {
        if (!isActive()) {
            throw new AccountBlockedException(accountNumber, status.name());
        }
    }

    /**
     * Requires the account not to be {@code CLOSED}.
     *
     * @throws AccountClosedException if the account is closed
     */
    private void requireNotClosed() {
        if (isClosed()) {
            throw new AccountClosedException(accountNumber, status.name());
        }
    }

    /**
     * Requires the account to be {@code BLOCKED}.
     *
     * @throws BusinessException with {@code ACCOUNT_NOT_BLOCKED} otherwise
     */
    private void requireBlocked() {
        if (!isBlocked()) {
            throw BusinessException.of(
                    AccountFaultCode.ACCOUNT_NOT_BLOCKED,
                    Map.of("accountNumber", accountNumber, "currentStatus", status));
        }
    }

    /**
     * Requires the account not to be {@code BLOCKED}.
     *
     * @throws AccountBlockedException if the account is blocked
     */
    private void requiredNotBlocked() {
        if (isBlocked()) {
            throw new AccountBlockedException(accountNumber, status.name());
        }
    }

    /**
     * Requires the balance to cover the given amount.
     *
     * <p>Builds the error with {@code getId().toString()}, so it must only be called on a persisted
     * account; a transient instance would raise {@link NullPointerException} instead.
     *
     * @param required the amount about to be debited
     * @throws InsufficientFundsException if the balance is lower than {@code required}
     */
    private void requireSufficientFunds(Money required) {
        if (!this.balance.isGreaterThanOrEqualTo(required)) {
            throw new InsufficientFundsException(getId().toString(), required, balance);
        }
    }

    /**
     * Requires the balance to be zero before closing.
     *
     * <p>Only a positive balance is rejected; a negative balance would pass.
     *
     * @throws BusinessException with {@code ACCOUNT_HAS_POSITIVE_BALANCE} if the balance is
     *     positive
     */
    private void requireZeroBalance() {
        if (this.balance.isGreaterThan(Money.zero(balance.currency()))) {
            throw BusinessException.of(
                    AccountFaultCode.ACCOUNT_HAS_POSITIVE_BALANCE,
                    Map.of("accountNumber", accountNumber, "balance", balance.amount()));
        }
    }

    /**
     * Requires a non-null, strictly positive amount.
     *
     * @param amount the amount to check
     * @throws IllegalArgumentException if the amount is null or not greater than zero
     */
    private static void requirePositiveAmount(Money amount) {
        if (amount == null || !amount.isGreaterThan(Money.zero(amount.currency()))) {
            throw new IllegalArgumentException("Transaction amount must be positive");
        }
    }

    /**
     * Validates the arguments of {@link #open}.
     *
     * <p>Checks presence only; format validation (document check digits, e-mail syntax) is done by
     * the caller.
     *
     * @param accountNumber the account number
     * @param type the account type
     * @param holderName the holder name
     * @param documentNumber the document number
     * @param email the e-mail address
     * @throws IllegalArgumentException if any argument is null or blank
     */
    private static void validateOpeningArgs(
            String accountNumber,
            AccountType type,
            String holderName,
            String documentNumber,
            String email) {
        if (accountNumber == null || accountNumber.isBlank())
            throw new IllegalArgumentException("accountNumber is required");
        if (type == null) throw new IllegalArgumentException("type is required");
        if (holderName == null || holderName.isBlank())
            throw new IllegalArgumentException("holderName is required");
        if (documentNumber == null || documentNumber.isBlank())
            throw new IllegalArgumentException("documentNumber is required");
        if (email == null || email.isBlank())
            throw new IllegalArgumentException("email is required");
    }
}
