package com.miqu3iasg.banking.transaction.service;

import com.miqu3iasg.banking.shared.domain.Money;
import com.miqu3iasg.banking.transaction.domain.Transaction;
import com.miqu3iasg.banking.transaction.domain.TransactionStatus;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import java.time.Instant;
import java.util.UUID;

/**
 * Event published when a transaction completes successfully.
 *
 * <p>Delivered in-process through Spring's {@code ApplicationEventPublisher} once the enclosing
 * database transaction commits; it is not written to the outbox and does not travel over a broker.
 * A listener therefore sees the event only after the row is durable, and no event is emitted if the
 * transaction rolls back.
 *
 * <p>{@code occurredAt} is the instant the event is created (after commit), not the transaction's
 * {@code createdAt}. The record copies the transaction's values and is not linked to the entity
 * afterwards.
 *
 * <p>A single-account event always has a {@code null} {@code counterpartAccountId} and a {@code
 * null} {@code referenceId}; only transfer legs carry them.
 *
 * @param transactionId the transaction identifier
 * @param accountId the account identifier
 * @param counterpartAccountId the counterpart account identifier, or {@code null}
 * @param type the transaction type
 * @param status the transaction status
 * @param amount the transaction amount
 * @param description the transaction description
 * @param referenceId the reference identifier, or {@code null}
 * @param occurredAt the instant the event occurred
 */
public record TransactionCompletedEvent(
        UUID transactionId,
        UUID accountId,
        UUID counterpartAccountId,
        TransactionType type,
        TransactionStatus status,
        Money amount,
        String description,
        String referenceId,
        Instant occurredAt) {

    /**
     * Creates an event for a single-account transaction (deposit or withdrawal).
     *
     * <p>Leaves {@code counterpartAccountId} and {@code referenceId} null, even when the
     * transaction itself has one; use {@link #ofTransferLeg} to keep the reference id.
     *
     * @param transaction the completed transaction, never {@code null}
     * @return a new {@link TransactionCompletedEvent} stamped with {@code Instant.now()}
     */
    public static TransactionCompletedEvent ofSingleAccount(Transaction transaction) {
        return new TransactionCompletedEvent(
                transaction.getId(),
                transaction.getAccountId(),
                null,
                transaction.getType(),
                transaction.getStatus(),
                transaction.getAmount(),
                transaction.getDescription(),
                null,
                Instant.now());
    }

    /**
     * Creates an event for a transfer leg.
     *
     * <p>Copies the transaction's {@code referenceId}, which both legs share, and records the other
     * account as {@code counterpartAccountId}.
     *
     * @param transaction the completed debit or credit leg, never {@code null}
     * @param counterpartAccountId the account on the other side of the transfer, never {@code null}
     * @return a new {@link TransactionCompletedEvent} stamped with {@code Instant.now()}
     */
    public static TransactionCompletedEvent ofTransferLeg(
            Transaction transaction, UUID counterpartAccountId) {
        return new TransactionCompletedEvent(
                transaction.getId(),
                transaction.getAccountId(),
                counterpartAccountId,
                transaction.getType(),
                transaction.getStatus(),
                transaction.getAmount(),
                transaction.getDescription(),
                transaction.getReferenceId(),
                Instant.now());
    }
}
