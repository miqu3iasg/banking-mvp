package com.miqu3iasg.banking.transaction.listener;

import static com.miqu3iasg.banking.transaction.listener.TransactionEventListener.PAYLOAD_SCHEMA_VERSION;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miqu3iasg.banking.shared.outbox.OutboxEvent;
import com.miqu3iasg.banking.shared.outbox.OutboxRepository;
import com.miqu3iasg.banking.transaction.audit.TransactionAuditRetryPayload;
import com.miqu3iasg.banking.transaction.audit.TransactionAuditService;
import com.miqu3iasg.banking.transaction.service.TransactionCompletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Writes the transaction audit entry for every {@link TransactionCompletedEvent}, falling back to
 * the outbox when the write fails.
 *
 * <p>The listener is a plain {@link EventListener} annotated {@link Async}, not a {@code
 * TransactionalEventListener}. The after-commit guarantee comes from {@code
 * TransactionEventPublisher}, which publishes inside {@code afterCommit}; the {@code @Async} part
 * only moves the database write to the application's default executor (a 4–8 thread pool with a
 * queue of 100, whose rejection policy runs the task on the calling thread). A listener failure
 * therefore never reaches the publisher.
 *
 * <p>On failure the event is serialized into a {@code TRANSACTION_AUDIT_RETRY} outbox row and
 * retried by the processor. If even that insert fails, the failure is logged as CRITICAL and
 * swallowed: the audit entry is lost and nothing retries it.
 *
 * <p>The serialization-failure fallback writes a reduced body tagged {@code
 * PAYLOAD_SERIALIZATION_FAILED}. The retry dispatcher rejects that sentinel, so such a row can only
 * exhaust its attempts and end {@code FAILED}.
 *
 * <p>The PIX and boleto branches are unreachable today: both webhooks write {@code
 * TransactionType.CREDIT} rows, so their receipts are audited as deposits.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TransactionEventListener {

    /** Schema version written into retry payloads; the dispatcher accepts only this value. */
    static final int PAYLOAD_SCHEMA_VERSION = 1;

    /** Outbox event type consumed by {@code TransactionAuditRetryDispatcher}. */
    private static final String AUDIT_RETRY_EVENT_TYPE = "TRANSACTION_AUDIT_RETRY";

    /**
     * Minimal JSON body used when the full retry payload cannot be serialized. It carries only the
     * version, transaction id and the sentinel status, so the dispatcher fails it deliberately.
     */
    private static final String PAYLOAD_SERIALIZATION_FAILED_TEMPLATE =
            """
    {
      "schemaVersion": %d,
      "transactionId": "%s",
      "status": "PAYLOAD_SERIALIZATION_FAILED"
    }
    """;

    /** Sink for the retry event written when the audit insert fails. */
    private final OutboxRepository outboxRepository;

    /** Serializes the retry payload with the application's configured mapper. */
    private final ObjectMapper objectMapper;

    /** Writes the audit entry in its own transaction. */
    private final TransactionAuditService auditService;

    /**
     * Handles a completed transaction event by recording an audit entry.
     *
     * <p>Runs asynchronously on the default executor. Any exception is caught and turned into an
     * outbox retry, so this method never throws to the publisher. The type switch is exhaustive
     * over {@code TransactionType}; the status is not consulted when choosing the audit action
     * (that happens inside {@code AuditAction.from}).
     *
     * @param event the completed transaction event, never {@code null}
     */
    @Async
    @EventListener(classes = TransactionCompletedEvent.class)
    public void onTransactionCompleted(TransactionCompletedEvent event) {
        log.debug(
                "Processing TransactionCompletedEvent: transactionId={} type={} status={} occurredAt={}",
                event.transactionId(),
                event.type(),
                event.status(),
                event.occurredAt());

        try {
            switch (event.type()) {
                case CREDIT -> auditService.recordDeposit(event);

                case DEBIT -> auditService.recordWithdrawal(event);

                case TRANSFER_DEBIT, TRANSFER_CREDIT -> auditService.recordTransferLeg(event);

                case PIX_DEBIT, PIX_CREDIT -> auditService.recordPixLeg(event);

                case BOLETO_PAYMENT -> auditService.recordBoletoPayment(event);
            }
        } catch (Exception ex) {
            handleFailure(event, ex);
        }
    }

    /**
     * Enqueues a retry event after the audit write failed.
     *
     * <p>Logs the failure with its cause, then inserts a PENDING outbox row in its own transaction.
     * A failure of that insert is logged as CRITICAL and swallowed, because there is nothing left
     * to retry with.
     *
     * <p>Public only because the listener calls it from the same class and tests may invoke it; it
     * is not part of the service contract.
     *
     * @param event the failed event, never {@code null}
     * @param cause the failure cause, never {@code null}; only its message and stack trace are used
     */
    public void handleFailure(TransactionCompletedEvent event, Exception cause) {
        log.error(
                "Audit write failed; enqueuing for Outbox retry: transactionId={} accountId={} type={} status={} referenceId={} cause={}",
                event.transactionId(),
                event.accountId(),
                event.type(),
                event.status(),
                event.referenceId(),
                cause.getMessage(),
                cause);

        try {
            outboxRepository.save(
                    OutboxEvent.of(
                            AUDIT_RETRY_EVENT_TYPE,
                            event.transactionId().toString(),
                            buildPayload(event)));
        } catch (Exception outboxEx) {
            log.error(
                    "CRITICAL — Outbox enqueue failed for audit retry: transactionId={} type={} status={} cause={}",
                    event.transactionId(),
                    event.type(),
                    event.status(),
                    outboxEx.getMessage(),
                    outboxEx);
        }
    }

    /**
     * Serializes the event into the retry payload.
     *
     * <p>On a serialization failure it logs and returns the reduced sentinel body instead of
     * throwing, so the outbox row is still written; the dispatcher then rejects that row on every
     * attempt.
     *
     * @param event the event to serialize
     * @return the JSON payload, never {@code null}
     */
    private String buildPayload(TransactionCompletedEvent event) {
        try {
            return objectMapper.writeValueAsString(
                    new TransactionAuditRetryPayload(
                            PAYLOAD_SCHEMA_VERSION,
                            event.transactionId().toString(),
                            event.accountId().toString(),
                            event.counterpartAccountId() != null
                                    ? event.counterpartAccountId().toString()
                                    : null,
                            event.type().name(),
                            event.status().name(),
                            event.amount().amount().toPlainString(),
                            event.amount().currency().getCurrencyCode(),
                            event.referenceId(),
                            event.occurredAt().toString(),
                            event.description()));
        } catch (Exception e) {
            log.error(
                    "Failed to serialise Outbox retry payload for transactionId={}: {}",
                    event.transactionId(),
                    e.getMessage(),
                    e);

            return PAYLOAD_SERIALIZATION_FAILED_TEMPLATE.formatted(
                    PAYLOAD_SCHEMA_VERSION, event.transactionId());
        }
    }
}
