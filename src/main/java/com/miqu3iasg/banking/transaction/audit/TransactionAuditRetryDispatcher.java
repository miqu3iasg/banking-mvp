package com.miqu3iasg.banking.transaction.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miqu3iasg.banking.shared.domain.Money;
import com.miqu3iasg.banking.shared.outbox.OutboxEvent;
import com.miqu3iasg.banking.shared.outbox.OutboxEventDispatcher;
import com.miqu3iasg.banking.transaction.domain.TransactionStatus;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import com.miqu3iasg.banking.transaction.service.TransactionCompletedEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Retries a failed transaction audit by replaying a {@code TRANSACTION_AUDIT_RETRY} outbox event.
 *
 * <p>Registered with the {@link com.miqu3iasg.banking.shared.outbox.OutboxProcessor} under the
 * event type {@code TRANSACTION_AUDIT_RETRY}. A dispatch failure marks the attempt failed and the
 * processor retries the event on its next poll (every five seconds by default). There is <em>no
 * backoff</em>: the retry gate is {@code last_attempt_at < now}. After {@code
 * OutboxEvent.MAX_ATTEMPTS} (three) attempts the event becomes {@code FAILED} and the audit entry
 * is lost.
 *
 * <p>A malformed payload fails the same way: JSON errors, unknown enum names, an unsupported schema
 * version and the {@code PAYLOAD_SERIALIZATION_FAILED} sentinel all raise, so the event burns
 * through its attempts rather than being skipped.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TransactionAuditRetryDispatcher implements OutboxEventDispatcher {

    /** Deserializes the outbox payload into a {@link TransactionAuditRetryPayload}. */
    private final ObjectMapper objectMapper;

    /** Writes the replayed audit entry; its {@code REQUIRES_NEW} transaction is independent. */
    private final TransactionAuditService auditService;

    /**
     * Returns the outbox event type this dispatcher handles.
     *
     * <p>Must stay unique among dispatchers: {@code OutboxProcessor} indexes them into a map and a
     * duplicate type fails application startup.
     *
     * @return {@code TRANSACTION_AUDIT_RETRY}
     */
    @Override
    public String eventType() {
        return "TRANSACTION_AUDIT_RETRY";
    }

    /**
     * Processes one outbox event: deserialize, validate, rebuild the event and write the audit row.
     *
     * <p>The sentinel status and any schema version other than {@code 1} are rejected before any
     * audit work, so a poison payload cannot masquerade as a valid retry. The rebuilt event is
     * routed by transaction type exactly like the live listener.
     *
     * @param event the outbox event to dispatch, never {@code null}
     * @throws Exception if the payload is not valid JSON, is missing required fields, carries the
     *     serialization-failure sentinel or an unsupported schema version, or the audit write
     *     fails; the processor records a failed attempt and retries on a later poll
     */
    @Override
    public void dispatch(OutboxEvent event) throws Exception {
        log.info(
                "Dispatching audit retry event: id={} aggregateId={}",
                event.getId(),
                event.getAggregateId());

        TransactionAuditRetryPayload payload =
                objectMapper.readValue(event.getPayload(), TransactionAuditRetryPayload.class);

        if (payload.status() != null && "PAYLOAD_SERIALIZATION_FAILED".equals(payload.status())) {
            throw new IllegalArgumentException(
                    "Cannot dispatch event with PAYLOAD_SERIALIZATION_FAILED status: id="
                            + event.getId());
        }

        if (payload.schemaVersion() != 1) {
            throw new IllegalArgumentException(
                    "Unsupported payload schema version: "
                            + payload.schemaVersion()
                            + " for event id="
                            + event.getId());
        }

        TransactionCompletedEvent reconstructedEvent = reconstructEvent(payload);

        switch (reconstructedEvent.type()) {
            case CREDIT -> auditService.recordDeposit(reconstructedEvent);

            case DEBIT -> auditService.recordWithdrawal(reconstructedEvent);
            case TRANSFER_DEBIT, TRANSFER_CREDIT ->
                    auditService.recordTransferLeg(reconstructedEvent);
            case PIX_DEBIT, PIX_CREDIT -> auditService.recordPixLeg(reconstructedEvent);

            case BOLETO_PAYMENT -> auditService.recordBoletoPayment(reconstructedEvent);
        }

        log.debug(
                "Successfully processed audit retry for transactionId={}", payload.transactionId());
    }

    /**
     * Rebuilds the original event from its string payload.
     *
     * <p>Every conversion is strict: an invalid UUID, enum name, number, currency code or timestamp
     * raises and fails the attempt. A {@code null} required field fails the same way, from the
     * conversion itself.
     *
     * @param payload the deserialized retry payload
     * @return the reconstructed completed-transaction event
     */
    private TransactionCompletedEvent reconstructEvent(TransactionAuditRetryPayload payload) {
        return new TransactionCompletedEvent(
                UUID.fromString(payload.transactionId()),
                UUID.fromString(payload.accountId()),
                payload.counterpartAccountId() != null
                        ? UUID.fromString(payload.counterpartAccountId())
                        : null,
                TransactionType.valueOf(payload.type()),
                TransactionStatus.valueOf(payload.status()),
                Money.of(new BigDecimal(payload.amount()), payload.currency()),
                payload.description(),
                payload.referenceId(),
                Instant.parse(payload.occurredAt()));
    }
}
