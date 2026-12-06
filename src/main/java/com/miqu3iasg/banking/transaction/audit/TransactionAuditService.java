package com.miqu3iasg.banking.transaction.audit;

import com.miqu3iasg.banking.shared.audit.AuditAction;
import com.miqu3iasg.banking.shared.audit.AuditLog;
import com.miqu3iasg.banking.shared.audit.AuditLogRepository;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import com.miqu3iasg.banking.transaction.service.TransactionCompletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes one {@code shared_audit_log} row per transaction lifecycle event.
 *
 * <p>Every public method is {@code REQUIRES_NEW}: the audit insert commits or rolls back on its
 * own, independently of the caller. That matters for the retry dispatcher, which runs inside the
 * outbox processor's batch transaction — an audit write survives even if the batch later rolls
 * back. No code reconciles on entity id, so replaying an event inserts another row.
 *
 * <p>An entry has entity type {@code TRANSACTION}, the transaction id, the action derived by {@code
 * AuditAction.from(type, status)}, a generated description, no actor ({@code actorId} is null) and
 * the JSON payload in {@code after_data}; {@code before_data} is null. The {@code createdAt}
 * timestamp comes from {@code AuditLog.of} and therefore from {@code Instant.now()}.
 *
 * <p>The description column accepts 500 characters. The generated texts interpolate only ids,
 * amounts, statuses and the reference id; they never include the transaction's own description.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TransactionAuditService {

    /** Value written to {@code shared_audit_log.entity_type} for every entry. */
    private static final String ENTITY_TYPE = "TRANSACTION";

    /** Target of the audit inserts; the table is not created by any Flyway migration. */
    private final AuditLogRepository auditLogRepository;

    /**
     * Records a deposit audit entry.
     *
     * <p>Describes the amount, currency, account and status. PIX and boleto receipts reach this
     * method too, because their ledger rows are {@code TransactionType.CREDIT}, so their audit text
     * says "Deposit".
     *
     * @param event the completed transaction event, never {@code null}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordDeposit(TransactionCompletedEvent event) {
        record(
                event,
                "Deposit of %s %s on account %s [%s]"
                        .formatted(
                                event.amount().amount().toPlainString(),
                                event.amount().currency().getCurrencyCode(),
                                event.accountId(),
                                event.status()));
    }

    /**
     * Records a withdrawal audit entry.
     *
     * <p>Describes the amount, currency, account and status, prefixed "Withdrawal of".
     *
     * @param event the completed transaction event, never {@code null}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordWithdrawal(TransactionCompletedEvent event) {
        record(
                event,
                "Withdrawal of %s %s from account %s [%s]"
                        .formatted(
                                event.amount().amount().toPlainString(),
                                event.amount().currency().getCurrencyCode(),
                                event.accountId(),
                                event.status()));
    }

    /**
     * Records one transfer leg.
     *
     * <p>Any type other than {@code TRANSFER_DEBIT} is described as a credit, so the caller must
     * pass one of the two transfer types. The reference id is included in the text.
     *
     * @param event the completed transaction event, never {@code null}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordTransferLeg(TransactionCompletedEvent event) {
        String direction =
                event.type() == TransactionType.TRANSFER_DEBIT ? "debit from" : "credit to";

        record(
                event,
                "Transfer %s account %s of %s %s (ref: %s) [%s]"
                        .formatted(
                                direction,
                                event.accountId(),
                                event.amount().amount().toPlainString(),
                                event.amount().currency().getCurrencyCode(),
                                event.referenceId(),
                                event.status()));
    }

    /**
     * Records one PIX leg.
     *
     * <p>Any type other than {@code PIX_DEBIT} is described as received. No current flow produces a
     * PIX-typed transaction, so this method is unreachable from the money-movement paths.
     *
     * @param event the completed transaction event, never {@code null}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordPixLeg(TransactionCompletedEvent event) {
        String direction = event.type() == TransactionType.PIX_DEBIT ? "sent from" : "received on";

        record(
                event,
                "PIX %s account %s of %s %s (ref: %s) [%s]"
                        .formatted(
                                direction,
                                event.accountId(),
                                event.amount().amount().toPlainString(),
                                event.amount().currency().getCurrencyCode(),
                                event.referenceId(),
                                event.status()));
    }

    /**
     * Records a boleto payment audit entry.
     *
     * <p>No current flow produces a {@code BOLETO_PAYMENT} transaction, so this method is
     * unreachable from the money-movement paths; boleto receipts are audited as deposits.
     *
     * @param event the completed transaction event, never {@code null}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordBoletoPayment(TransactionCompletedEvent event) {
        record(
                event,
                "Boleto payment of %s %s from account %s (ref: %s) [%s]"
                        .formatted(
                                event.amount().amount().toPlainString(),
                                event.amount().currency().getCurrencyCode(),
                                event.accountId(),
                                event.referenceId(),
                                event.status()));
    }

    /**
     * Builds and saves the audit row shared by every public method.
     *
     * <p>The snapshot is the transaction event serialized by {@link TransactionAuditPayload}; the
     * actor is left null because the event carries no principal. A persistence failure propagates,
     * which is what lets the listener and the retry dispatcher treat the audit as failed.
     *
     * @param event the completed transaction event
     * @param description the human-readable action summary
     */
    private void record(TransactionCompletedEvent event, String description) {
        String payload =
                TransactionAuditPayload.builder()
                        .transactionId(event.transactionId().toString())
                        .accountId(event.accountId().toString())
                        .counterpartAccountId(
                                event.counterpartAccountId() != null
                                        ? event.counterpartAccountId().toString()
                                        : null)
                        .type(event.type().name())
                        .status(event.status().name())
                        .amount(event.amount().amount().toPlainString())
                        .currency(event.amount().currency().getCurrencyCode())
                        .referenceId(event.referenceId())
                        .description(event.description())
                        .build()
                        .toJson();

        AuditLog entry =
                AuditLog.of(
                        ENTITY_TYPE,
                        event.transactionId(),
                        AuditAction.from(event.type(), event.status()),
                        null,
                        description,
                        null,
                        payload);

        auditLogRepository.save(entry);

        log.debug(
                "Transaction audit recorded: action={} entityId={} status={}",
                entry.getAction(),
                entry.getEntityId(),
                event.status());
    }
}
