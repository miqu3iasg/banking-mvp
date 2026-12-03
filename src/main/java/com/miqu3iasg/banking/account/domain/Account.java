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
 * closing. Transitions are validated before mutation. Balance is a {@link Money} value object,
 * ensuring currency consistency.
 *
 * <p>Extends {@link AuditableEntity} for audit columns ({@code id}, {@code createdAt}, {@code
 * updatedAt}, {@code createdBy}, {@code updatedBy}, {@code version}). The {@code version} field
 * supports optimistic locking.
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
/** Class Account. */
public class Account extends AuditableEntity {
    /** The Account Number. */
    @Column(name = "account_number", nullable = false, unique = true, length = 8)
    private String accountNumber;

    /** The Type. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountType type;

    /** The Status. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status;

    /** The Embedded. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(
                name = "amount",
                column = @Column(name = "balance", nullable = false, precision = 19, scale = 4)),
        @AttributeOverride(
                name = "currency",
                column = @Column(name = "currency_code", nullable = false, length = 3))
    })
    /** The Balance. */
    private Money balance;

    /** The Holder Name. */
    @Column(name = "holder_name", nullable = false)
    private String holderName;

    /** The Document Number. */
    @Column(name = "document_number", nullable = false, length = 18)
    private String documentNumber;

    /** The Email. */
    @Column(name = "email", nullable = false)
    private String email;

    /**
     * Opens a new account with the given details.
     *
     * <p>Validates arguments, initializes the account in {@code ACTIVE} status with a zero balance,
     * and returns the unpersisted instance.
     *
     * @param accountNumber the account number
     * @param type the account type
     * @param holderName the account holder name
     * @param documentNumber the document number (CPF/CNPJ)
     * @param email the account holder email
     * @return a new {@link Account} instance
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
     * <p>Requires the account to be active and the amount to be positive.
     *
     * @param amount the amount to credit, never {@code null}
     */
    public void credit(Money amount) {
        requireActive();
        requirePositiveAmount(amount);
        this.balance = this.balance.add(amount);
    }

    /**
     * Debits the given amount from this account.
     *
     * <p>Requires the account to be active, the amount to be positive, and sufficient funds.
     *
     * @param amount the amount to debit, never {@code null}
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
     * <p>Requires the account to not already be blocked and not closed.
     */
    public void block() {
        requiredNotBlocked();
        requireNotClosed();
        this.status = AccountStatus.BLOCKED;
    }

    /**
     * Unblocks this account, restoring transaction capabilities.
     *
     * <p>Requires the account to be blocked.
     */
    public void unblock() {
        requireBlocked();
        this.status = AccountStatus.ACTIVE;
    }

    /**
     * Closes this account permanently.
     *
     * <p>Requires the account to be active and have a zero balance. Closed accounts cannot be
     * reopened.
     */
    public void close() {
        requireActive();
        requireZeroBalance();
        this.status = AccountStatus.CLOSED;
    }

    public boolean isActive() {
        return this.status == AccountStatus.ACTIVE;
    }

    public boolean isClosed() {
        return this.status == AccountStatus.CLOSED;
    }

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

    private void requireActive() {
        if (!isActive()) {
            throw new AccountBlockedException(accountNumber, status.name());
        }
    }

    private void requireNotClosed() {
        if (isClosed()) {
            throw new AccountClosedException(accountNumber, status.name());
        }
    }

    private void requireBlocked() {
        if (!isBlocked()) {
            throw BusinessException.of(
                    AccountFaultCode.ACCOUNT_NOT_BLOCKED,
                    Map.of("accountNumber", accountNumber, "currentStatus", status));
        }
    }

    private void requiredNotBlocked() {
        if (isBlocked()) {
            throw new AccountBlockedException(accountNumber, status.name());
        }
    }

    private void requireSufficientFunds(Money required) {
        if (!this.balance.isGreaterThanOrEqualTo(required)) {
            throw new InsufficientFundsException(getId().toString(), required, balance);
        }
    }

    private void requireZeroBalance() {
        if (this.balance.isGreaterThan(Money.zero(balance.currency()))) {
            throw BusinessException.of(
                    AccountFaultCode.ACCOUNT_HAS_POSITIVE_BALANCE,
                    Map.of("accountNumber", accountNumber, "balance", balance.amount()));
        }
    }

    private static void requirePositiveAmount(Money amount) {
        if (amount == null || !amount.isGreaterThan(Money.zero(amount.currency()))) {
            throw new IllegalArgumentException("Transaction amount must be positive");
        }
    }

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
