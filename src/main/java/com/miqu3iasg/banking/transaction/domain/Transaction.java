package com.miqu3iasg.banking.transaction.domain;

import com.miqu3iasg.banking.shared.domain.AuditableEntity;
import com.miqu3iasg.banking.shared.domain.Money;
import com.miqu3iasg.banking.transaction.exception.SameAccountTransferException;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Entity representing a financial transaction in the {@code transactions} table.
 *
 * <p>Captures debits, credits, and transfer legs. Each transaction is linked to an account,
 * optionally to a counterpart account, and carries an idempotency key for duplicate detection. Uses
 * {@link Money} for amount/currency consistency.
 *
 * <p>Extends {@link AuditableEntity} for audit columns. The {@code version} field supports
 * optimistic locking.
 */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "transactions",
        indexes = {
            @Index(
                    name = "idx_transactions_account_created",
                    columnList = "account_id, created_at"),
            @Index(
                    name = "idx_transactions_idempotency",
                    columnList = "idempotency_key, type",
                    unique = true),
            @Index(name = "idx_transactions_reference", columnList = "reference_id")
        })
/** Class Transaction. */
public class Transaction extends AuditableEntity {
    /** The Account. */
    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    /** The Counterpart Account. */
    @Column(name = "counterpart_account_id")
    private UUID counterpartAccountId;

    /** The Type. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionType type;

    /** The Status. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionStatus status;

    /** The Embedded. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(
                name = "amount",
                column = @Column(name = "amount", nullable = false, precision = 19, scale = 4)),
        @AttributeOverride(
                name = "currency",
                column = @Column(name = "currency_code", nullable = false, length = 3))
    })
    /** The Amount. */
    private Money amount;

    /** The Description. */
    @Column(name = "description")
    private String description;

    /** The Idempotency Key. */
    @Column(name = "idempotency_key", nullable = false)
    private String idempotencyKey;

    /** The Reference. */
    @Column(name = "reference_id")
    private String referenceId;

    /**
     * Creates a transfer pair: a debit leg on the origin account and a credit leg on the
     * destination account. Both legs share the same idempotency key and reference ID.
     *
     * <p>Throws {@link SameAccountTransferException} if origin and destination are the same
     * account.
     *
     * @param originAccountId the origin account identifier
     * @param destinationAccountId the destination account identifier
     * @param amount the transfer amount, never {@code null}
     * @param description the transaction description
     * @param idempotencyKey the idempotency key, never blank
     * @return a list containing the debit and credit transactions
     */
    public static List<Transaction> transfer(
            UUID originAccountId,
            UUID destinationAccountId,
            Money amount,
            String description,
            String idempotencyKey) {
        if (destinationAccountId.equals(originAccountId)) {
            throw new SameAccountTransferException(originAccountId);
        }

        requireAccountId(originAccountId);
        requireAccountId(destinationAccountId);
        requirePositiveAmount(amount);
        requireIdempotencyKey(idempotencyKey);

        String transferReferenceId = UUID.randomUUID().toString();

        Transaction debit =
                create(
                        originAccountId,
                        destinationAccountId,
                        TransactionType.TRANSFER_DEBIT,
                        amount,
                        description,
                        idempotencyKey,
                        transferReferenceId);

        Transaction credit =
                create(
                        destinationAccountId,
                        originAccountId,
                        TransactionType.TRANSFER_CREDIT,
                        amount,
                        description,
                        idempotencyKey,
                        transferReferenceId);

        return List.of(debit, credit);
    }

    /**
     * Creates a debit transaction.
     *
     * @param accountId the account identifier
     * @param amount the amount, never {@code null}
     * @param description the transaction description
     * @param idempotencyKey the idempotency key, never blank
     * @return a new {@link Transaction} in PENDING status
     */
    public static Transaction debit(
            UUID accountId, Money amount, String description, String idempotencyKey) {
        requireAccountId(accountId);
        requirePositiveAmount(amount);
        requireIdempotencyKey(idempotencyKey);

        return create(
                accountId, null, TransactionType.DEBIT, amount, description, idempotencyKey, null);
    }

    /**
     * Creates a credit transaction.
     *
     * @param accountId the account identifier
     * @param amount the amount, never {@code null}
     * @param description the transaction description
     * @param idempotencyKey the idempotency key, never blank
     * @return a new {@link Transaction} in PENDING status
     */
    public static Transaction credit(
            UUID accountId, Money amount, String description, String idempotencyKey) {
        requireAccountId(accountId);
        requirePositiveAmount(amount);
        requireIdempotencyKey(idempotencyKey);

        return create(
                accountId, null, TransactionType.CREDIT, amount, description, idempotencyKey, null);
    }

    /**
     * Marks this transaction as failed.
     *
     * <p>Only {@code PENDING} transactions can be failed.
     *
     * @throws IllegalStateException if the transaction is not PENDING
     */
    public void fail() {
        if (this.status != TransactionStatus.PENDING) {
            throw new IllegalStateException(
                    "Only PENDING transactions can be marked as failed. Current status: " + status);
        }
        this.status = TransactionStatus.FAILED;
    }

    /**
     * Marks this transaction as completed.
     *
     * <p>Only {@code PENDING} transactions can be completed.
     *
     * @throws IllegalStateException if the transaction is not PENDING
     */
    public void complete() {
        if (this.status != TransactionStatus.PENDING) {
            throw new IllegalStateException(
                    "Only PENDING transactions can be completed. Current status: " + status);
        }
        this.status = TransactionStatus.COMPLETED;
    }

    public boolean isCompleted() {
        return this.status == TransactionStatus.COMPLETED;
    }

    public boolean isPending() {
        return this.status == TransactionStatus.PENDING;
    }

    public boolean isFailed() {
        return this.status == TransactionStatus.FAILED;
    }

    private static Transaction create(
            UUID accountId,
            UUID counterpartAccountId,
            TransactionType type,
            Money amount,
            String description,
            String idempotencyKey,
            String referenceId) {
        Transaction t = new Transaction();
        t.accountId = accountId;
        t.counterpartAccountId = counterpartAccountId;
        t.type = type;
        t.amount = amount;
        t.description = description;
        t.idempotencyKey = idempotencyKey;
        t.referenceId = referenceId;
        t.status = TransactionStatus.COMPLETED;
        return t;
    }

    private static void requireAccountId(UUID accountId) {
        if (accountId == null) throw new IllegalArgumentException("accountId is required");
    }

    private static void requirePositiveAmount(Money amount) {
        if (amount == null || !amount.isGreaterThan(Money.zero(amount.currency()))) {
            throw new IllegalArgumentException("Transaction amount must be positive");
        }
    }

    private static void requireIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("idempotencyKey is required");
        }
    }
}
