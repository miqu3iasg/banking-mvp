package com.miqu3iasg.banking.transaction.audit;

/**
 * Payload of a {@code TRANSACTION_AUDIT_RETRY} outbox event, enough to rebuild the original {@link
 * com.miqu3iasg.banking.transaction.service.TransactionCompletedEvent}.
 *
 * <p>Ids, enums, the amount and the timestamp are stored as strings and parsed back by the
 * dispatcher; a malformed value makes the dispatch fail and the event is retried. {@code
 * schemaVersion} must be {@code 1}: the dispatcher rejects any other value.
 *
 * <p>When the listener cannot serialize the event it stores a reduced body whose {@code status} is
 * {@code PAYLOAD_SERIALIZATION_FAILED}. The dispatcher treats that sentinel as a hard error, so the
 * event only ends in {@code FAILED} after exhausting its attempts.
 *
 * @param schemaVersion payload format version; only {@code 1} is accepted
 * @param transactionId the transaction identifier as a UUID string
 * @param accountId the account identifier as a UUID string
 * @param counterpartAccountId the counterpart account identifier, or {@code null}
 * @param type the {@code TransactionType} name
 * @param status the {@code TransactionStatus} name, or the serialization-failure sentinel
 * @param amount the amount as a plain decimal string
 * @param currency the ISO 4217 currency code
 * @param referenceId the transfer correlation id, or {@code null}
 * @param occurredAt the event instant as an ISO-8601 string
 * @param description the transaction description, or {@code null}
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
