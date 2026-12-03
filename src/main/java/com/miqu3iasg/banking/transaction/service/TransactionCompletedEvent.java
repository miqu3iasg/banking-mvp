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
 * <p>Carries the transaction details for downstream consumers such as audit logging and
 * notification services.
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
     * Creates an event for a single-account transaction.
     *
     * @param transaction the completed transaction, never {@code null}
     * @return a new {@link TransactionCompletedEvent}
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
     * @param transaction the completed transaction, never {@code null}
     * @param counterpartAccountId the counterpart account identifier
     * @return a new {@link TransactionCompletedEvent}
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
