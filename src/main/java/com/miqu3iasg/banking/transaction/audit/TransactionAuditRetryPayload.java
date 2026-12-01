package com.miqu3iasg.banking.transaction.audit;

/**
 * Payload for {@code TRANSACTION_AUDIT_RETRY} outbox events.
 *
 * <p>Contains all information needed to reconstruct a {@link TransactionCompletedEvent} for audit
 * retry processing.
 *
 * @param schemaVersion the payload schema version
 * @param transactionId the transaction identifier
 * @param accountId the account identifier
 * @param counterpartAccountId the counterpart account identifier, or {@code null}
 * @param type the transaction type
 * @param status the transaction status
 * @param amount the transaction amount as a plain string
 * @param currency the ISO 4217 currency code
 * @param referenceId the reference identifier, or {@code null}
 * @param occurredAt the instant the event occurred
 * @param description the human-readable description
 */
public record TransactionAuditRetryPayload(
        int schemaVersion,
        String transactionId,
        String accountId,
        String counterpartAccountId,
        String type,
        String status,
        String amount,
        String currency,
        String referenceId,
        String occurredAt,
        String description) {}
