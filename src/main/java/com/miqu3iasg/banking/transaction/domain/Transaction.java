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
 * One ledger row in the {@code transactions} table.
 *
 * <p>Each row belongs to a single account; a transfer writes two rows, a debit leg and a credit
 * leg, that share the same idempotency key and value in {@code reference_id} and point at each
 * other through {@code counterpart_account_id}. The unique index covers {@code (account_id,
 * idempotency_key, type)}, which allows both legs and identical keys on different accounts while
 * still rejecting a replayed single-account transaction.
 *
 * <p>Rows are immutable in practice: the status is written as {@link TransactionStatus#COMPLETED}
 * by the factory methods and no service changes it afterwards. The amount is stored as {@code
 * NUMERIC(19,4)} and the description column accepts up to 500 characters. {@link Money} pairs the
 * amount with its currency.
 *
 * <p>The inherited {@code version} column supports optimistic locking, but because no code updates
 * a row, a conflict cannot occur today.
 *
 * <p>Construct through {@link #debit}, {@link #credit} or {@link #transfer}; the protected no-arg
 * constructor exists only for JPA.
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
                    columnList = "account_id, idempotency_key, type",
                    unique = true),
            @Index(name = "idx_transactions_reference", columnList = "reference_id")
        })
public class Transaction extends AuditableEntity {
    /**
     * Account whose balance this row moves. The column references {@code accounts(id)}, but the
     * entity maps the raw id instead of a {@code @ManyToOne} association.
     */
    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    /** The other account of a transfer leg; {@code null} for a deposit or withdrawal. */
    @Column(name = "counterpart_account_id")
    private UUID counterpartAccountId;

    /** Direction and origin of the movement, stored as its enum name. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionType type;

    /** Lifecycle state; always {@link TransactionStatus#COMPLETED} for a persisted row. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionStatus status;

    /**
     * Amount and currency, mapped to {@code amount NUMERIC(19,4)} and {@code currency_code
     * CHAR(3)}.
     */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(
                name = "amount",
                column = @Column(name = "amount", nullable = false, precision = 19, scale = 4)),
        @AttributeOverride(
                name = "currency",
                column = @Column(name = "currency_code", nullable = false, length = 3))
    })
    private Money amount;

    /** Optional free text from the request; the column accepts at most 500 characters. */
    @Column(name = "description")
    private String description;

    /** Key of the request that produced the row, shared by both transfer legs. */
    @Column(name = "idempotency_key", nullable = false)
    private String idempotencyKey;

    /** Transfer correlation id shared by both legs, or the provider id for PIX and boleto rows. */
    @Column(name = "reference_id")
    private String referenceId;

    /**
     * Creates a transfer pair: a debit leg on the origin account and a credit leg on the
     * destination account. Both legs share the same idempotency key and reference ID.
     *
     * <p>Both legs are created with status {@link TransactionStatus#COMPLETED}. They share the
     * idempotency key and a freshly generated {@code referenceId}; each one's {@code
     * counterpartAccountId} points at the other account.
     *
     * <p>The same-account guard runs before the null checks, so a {@code null} destination throws
     * {@link NullPointerException} here while a {@code null} origin is rejected with {@link
     * IllegalArgumentException}. The guard also means the service layer only discovers a
     * self-transfer after it has debited and credited the same entity in memory.
     *
     * @param originAccountId the origin account identifier
     * @param destinationAccountId the destination account identifier
     * @param amount the transfer amount, never {@code null}
     * @param description the transaction description
     * @param idempotencyKey the idempotency key, never blank
     * @return a two-element list: debit leg first, credit leg second
     * @throws SameAccountTransferException if origin and destination are equal
     * @throws IllegalArgumentException if an account id is null, the amount is not positive, or the
     *     key is null or blank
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
     * @return a new {@link Transaction} already in {@link TransactionStatus#COMPLETED} status
     * @throws IllegalArgumentException if the account id or amount is {@code null}, the amount is
     *     not strictly positive, or the key is {@code null} or blank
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
     * @return a new {@link Transaction} already in {@link TransactionStatus#COMPLETED} status
     * @throws IllegalArgumentException if the account id or amount is {@code null}, the amount is
     *     not strictly positive, or the key is {@code null} or blank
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
     * <p>Only {@code PENDING} transactions can be failed. No production code calls this and no row
     * is persisted as {@code PENDING}, so calling it on a managed transaction always throws.
     *
     * @throws IllegalStateException if the transaction is not {@code PENDING}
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
     * <p>Only {@code PENDING} transactions can be completed. Rows are created already completed, so
     * this method has no production caller and a persisted row cannot use it.
     *
     * @throws IllegalStateException if the transaction is not {@code PENDING}
     */
    public void complete() {
        if (this.status != TransactionStatus.PENDING) {
            throw new IllegalStateException(
                    "Only PENDING transactions can be completed. Current status: " + status);
        }
        this.status = TransactionStatus.COMPLETED;
    }

    /**
     * Tells whether the status is {@link TransactionStatus#COMPLETED}.
     *
     * <p>Nothing calls this, in production or in tests; it exists for symmetry with {@link
     * #isPending()} and {@link #isFailed()}.
     *
     * @return {@code true} when completed
     */
    public boolean isCompleted() {
        return this.status == TransactionStatus.COMPLETED;
    }

    /**
     * Tells whether the status is {@link TransactionStatus#PENDING}.
     *
     * <p>No persisted row is pending, so this is always {@code false} in the current flows.
     *
     * @return {@code true} when pending
     */
    public boolean isPending() {
        return this.status == TransactionStatus.PENDING;
    }

    /**
     * Tells whether the status is {@link TransactionStatus#FAILED}.
     *
     * @return {@code true} when failed; always {@code false} in the current flows
     */
    public boolean isFailed() {
        return this.status == TransactionStatus.FAILED;
    }

    /**
     * Builds a completed row from already validated values.
     *
     * <p>Sets the status directly instead of calling {@link #complete()} so the factory methods can
     * create rows outside a transaction; the entity is not persisted here.
     *
     * @param accountId the owning account
     * @param counterpartAccountId the other account, or {@code null}
     * @param type the movement type
     * @param amount the amount and currency
     * @param description the free-text description
     * @param idempotencyKey the request key
     * @param referenceId the correlation id, or {@code null}
     * @return an unpersisted transaction in {@code COMPLETED} status
     */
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

    /**
     * Rejects a missing account id.
     *
     * @param accountId the id to check
     * @throws IllegalArgumentException if {@code accountId} is {@code null}
     */
    private static void requireAccountId(UUID accountId) {
        if (accountId == null) throw new IllegalArgumentException("accountId is required");
    }

    /**
     * Rejects a missing, zero or negative amount.
     *
     * @param amount the amount to check
     * @throws IllegalArgumentException if {@code amount} is {@code null} or not strictly positive
     */
    private static void requirePositiveAmount(Money amount) {
        if (amount == null || !amount.isGreaterThan(Money.zero(amount.currency()))) {
            throw new IllegalArgumentException("Transaction amount must be positive");
        }
    }

    /**
     * Rejects a missing or blank idempotency key.
     *
     * @param idempotencyKey the key to check
     * @throws IllegalArgumentException if the key is {@code null} or blank
     */
    private static void requireIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("idempotencyKey is required");
        }
    }
}
