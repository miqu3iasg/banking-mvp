package com.miqu3iasg.banking.pix.service;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.pix.api.dto.CreatePixChargeRequest;
import com.miqu3iasg.banking.pix.config.EfiPixProperties;
import com.miqu3iasg.banking.pix.domain.PixCharge;
import com.miqu3iasg.banking.pix.domain.PixChargeStatus;
import com.miqu3iasg.banking.pix.domain.PixKey;
import com.miqu3iasg.banking.pix.domain.PixKeyStatus;
import com.miqu3iasg.banking.pix.exception.PixChargeNotFoundException;
import com.miqu3iasg.banking.pix.exception.PixKeyNotFoundException;
import com.miqu3iasg.banking.pix.gateway.PixChargeCreationResponse;
import com.miqu3iasg.banking.pix.gateway.PixChargeRequest;
import com.miqu3iasg.banking.pix.gateway.PixChargeResponse;
import com.miqu3iasg.banking.pix.gateway.PixGateway;
import com.miqu3iasg.banking.pix.metrics.PixMetrics;
import com.miqu3iasg.banking.pix.repository.PixChargeRepository;
import com.miqu3iasg.banking.pix.repository.PixKeyRepository;
import com.miqu3iasg.banking.shared.domain.Money;
import com.miqu3iasg.banking.shared.exception.AccountNotFoundException;
import com.miqu3iasg.banking.shared.idempotency.IdempotentOperationExecutor;
import com.miqu3iasg.banking.transaction.domain.Transaction;
import com.miqu3iasg.banking.transaction.repository.TransactionRepository;
import com.miqu3iasg.banking.transaction.service.TransactionEventPublisher;
import io.micrometer.core.instrument.Timer;
import io.micrometer.observation.annotation.Observed;
import java.time.Instant;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Service for PIX charge operations: creation, retrieval, cancellation, and webhook payment
 * processing.
 *
 * <p>Uses {@link TransactionTemplate} for atomicity between charge persistence, gateway call
 * outcome, and idempotency completion (ADR-014). All mutating operations are idempotent via {@link
 * IdempotentOperationExecutor}.
 */
@Slf4j
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@Service
public class PixService {

    /** The Operation Create Charge. */
    private static final String OPERATION_CREATE_CHARGE = "PIX_CREATE_CHARGE";

    /** The Operation Webhook Payment. */
    private static final String OPERATION_WEBHOOK_PAYMENT = "PIX_WEBHOOK_PAYMENT";

    /** The Charge Repository. */
    private final PixChargeRepository chargeRepository;

    /** The Key Repository. */
    private final PixKeyRepository keyRepository;

    /** The Account Repository. */
    private final AccountRepository accountRepository;

    /** The Transaction Repository. */
    private final TransactionRepository transactionRepository;

    /** The Pix Gateway. */
    private final PixGateway pixGateway;

    /** The Idempotent Operation Executor. */
    private final IdempotentOperationExecutor idempotentOperationExecutor;

    /** The Transaction Event Publisher. */
    private final TransactionEventPublisher transactionEventPublisher;

    /** The Metrics. */
    private final PixMetrics metrics;

    /** The Efi Pix Properties. */
    private final EfiPixProperties efiPixProperties;

    /** The Transaction Template. */
    private final TransactionTemplate transactionTemplate;

    /** The Pix Charge Timer. */
    private final Timer pixChargeTimer;

    /** The Pix Webhook Timer. */
    private final Timer pixWebhookTimer;

    /**
     * Constructs a PixService.
     *
     * @param chargeRepositoryValue the chargeRepositoryValue.
     * @param keyRepositoryValue the keyRepositoryValue.
     * @param accountRepositoryValue the accountRepositoryValue.
     * @param transactionRepositoryValue the transactionRepositoryValue.
     * @param pixGatewayValue the pixGatewayValue.
     * @param idempotentOperationExecutorValue the idempotentOperationExecutorValue.
     * @param transactionEventPublisherValue the transactionEventPublisherValue.
     * @param metricsValue the metricsValue.
     * @param transactionManager the platform transaction manager
     * @param efiPixPropertiesValue the Efi Pix properties.
     */
    public PixService(
            PixChargeRepository chargeRepositoryValue,
            PixKeyRepository keyRepositoryValue,
            AccountRepository accountRepositoryValue,
            TransactionRepository transactionRepositoryValue,
            PixGateway pixGatewayValue,
            IdempotentOperationExecutor idempotentOperationExecutorValue,
            TransactionEventPublisher transactionEventPublisherValue,
            PixMetrics metricsValue,
            EfiPixProperties efiPixPropertiesValue,
            PlatformTransactionManager transactionManager) {
        this.chargeRepository = chargeRepositoryValue;
        this.keyRepository = keyRepositoryValue;
        this.accountRepository = accountRepositoryValue;
        this.transactionRepository = transactionRepositoryValue;
        this.pixGateway = pixGatewayValue;
        this.idempotentOperationExecutor = idempotentOperationExecutorValue;
        this.transactionEventPublisher = transactionEventPublisherValue;
        this.metrics = metricsValue;
        this.efiPixProperties = efiPixPropertiesValue;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.pixChargeTimer =
                Timer.builder("pix.charge.timer")
                        .description("PIX charge creation processing time")
                        .register(metrics.getRegistry());
        this.pixWebhookTimer =
                Timer.builder("pix.webhook.timer")
                        .description("PIX webhook payment processing time")
                        .register(metrics.getRegistry());
    }

    /**
     * Creates a PIX charge for the given account.
     *
     * <p>The operation is idempotent: replaying the same key returns the cached response. The
     * charge is persisted locally as PENDING before calling the provider, ensuring traceability
     * even on PSP timeouts.
     *
     * @param accountId the account identifier
     * @param userId the authenticated user identifier
     * @param request the charge creation request, never {@code null}
     * @param idempotencyKey the idempotency key, never blank
     * @return the charge response
     */
    @Observed(name = "pix.create-charge", contextualName = "PixService.createCharge")
    public PixChargeResponse createCharge(
            UUID accountId, UUID userId, CreatePixChargeRequest request, String idempotencyKey) {
        return idempotentOperationExecutor.execute(
                userId.toString(),
                idempotencyKey,
                OPERATION_CREATE_CHARGE,
                PixChargeResponse.class,
                () -> executeCreateCharge(accountId, userId, request, idempotencyKey));
    }

    /**
     * Internal execution of charge creation within a transaction template.
     *
     * @param accountId the accountId.
     * @param userId the userId.
     * @param request the request.
     * @param idempotencyKey the idempotencyKey.
     * @return the result.
     */
    PixChargeResponse executeCreateCharge(
            UUID accountId, UUID userId, CreatePixChargeRequest request, String idempotencyKey) {
        Timer.Sample sample = Timer.start();
        PixChargeResponse result =
                transactionTemplate.execute(
                        status -> {
                            Account account =
                                    accountRepository
                                            .findById(accountId)
                                            .filter(
                                                    a ->
                                                            a.getCreatedBy() != null
                                                                    && a.getCreatedBy()
                                                                            .equals(userId))
                                            .orElseThrow(
                                                    () -> new AccountNotFoundException(accountId));

                            String activeKey =
                                    keyRepository
                                            .findByAccountIdAndStatus(
                                                    accountId, PixKeyStatus.ACTIVE)
                                            .stream()
                                            .findFirst()
                                            .map(PixKey::getValue)
                                            .orElseThrow(
                                                    () ->
                                                            new PixKeyNotFoundException(
                                                                    "No active PIX key found for accountId=[%s]"
                                                                            .formatted(accountId)));

                            String txid = generateTxid();

                            PixCharge charge =
                                    PixCharge.create(
                                            accountId,
                                            request.amount(),
                                            request.payerName(),
                                            request.payerCpfCnpj(),
                                            txid,
                                            efiPixProperties.chargeExpiresInSeconds());

                            PixChargeRequest gatewayRequest =
                                    PixChargeRequest.from(
                                            charge,
                                            activeKey,
                                            efiPixProperties.chargeExpiresInSeconds());

                            PixChargeCreationResponse gatewayResponse =
                                    metrics.timeChargeCreation(
                                            () -> pixGateway.createCharge(gatewayRequest));

                            charge.enrichWithProviderData(
                                    gatewayResponse.txid(),
                                    gatewayResponse.location(),
                                    gatewayResponse.copyPaste());

                            chargeRepository.save(charge);

                            log.info(
                                    "PIX charge created: txid=[{}] account=[{}] amount=[{}]",
                                    txid,
                                    accountId,
                                    request.amount());

                            return PixChargeResponse.from(charge);
                        });
        sample.stop(pixChargeTimer);
        return result;
    }

    /**
     * Retrieves a PIX charge by txid, scoped to the given account and user.
     *
     * @param txid the PIX transaction ID
     * @param accountId the account identifier
     * @param userId the authenticated user identifier
     * @return the charge response
     * @throws PixChargeNotFoundException if the charge is not found or not owned by the user
     */
    @Transactional(readOnly = true)
    @Observed(name = "pix.get-charge", contextualName = "PixService.getCharge")
    public PixChargeResponse getCharge(String txid, UUID accountId, UUID userId) {
        return chargeRepository
                .findByTxid(txid)
                .filter(c -> c.getAccountId().equals(accountId))
                .map(
                        charge -> {
                            Account account =
                                    accountRepository
                                            .findById(charge.getAccountId())
                                            .orElseThrow(
                                                    () -> new PixChargeNotFoundException(txid));
                            if (!account.isOwnedBy(userId)) {
                                throw new PixChargeNotFoundException(txid);
                            }
                            return PixChargeResponse.from(charge);
                        })
                .orElseThrow(() -> new PixChargeNotFoundException(txid));
    }

    /**
     * Cancels a PIX charge.
     *
     * <p>No-op if the charge is already cancelled.
     *
     * @param txid the PIX transaction ID
     * @param accountId the account identifier
     * @param userId the authenticated user identifier
     * @throws PixChargeNotFoundException if the charge is not found or not owned by the user
     */
    @Transactional
    @Observed(name = "pix.cancel-charge", contextualName = "PixService.cancelCharge")
    public void cancelCharge(String txid, UUID accountId, UUID userId) {
        var charge =
                chargeRepository
                        .findByTxid(txid)
                        .filter(c -> c.getAccountId().equals(accountId))
                        .orElseThrow(() -> new PixChargeNotFoundException(txid));

        if (charge.isCancelled()) return;

        Account account =
                accountRepository
                        .findById(charge.getAccountId())
                        .orElseThrow(() -> new PixChargeNotFoundException(txid));
        if (!account.isOwnedBy(userId)) {
            throw new PixChargeNotFoundException(txid);
        }

        pixGateway.cancelCharge(txid);

        charge.cancel();
        chargeRepository.save(charge);

        log.info("PIX charge cancelled: txid={} accountId={}", txid, accountId);
    }

    /**
     * Processes a PIX webhook payment notification.
     *
     * <p>The operation is idempotent: replaying the same key returns the cached response. If the
     * charge is already PAID, processing is skipped.
     *
     * @param txid the PIX transaction ID
     * @param paidAt the instant the payment was received
     * @param idempotencyKey the idempotency key, never blank
     */
    @Transactional
    @Observed(
            name = "pix.process-webhook-payment",
            contextualName = "PixService.processWebhookPayment")
    public void processWebhookPayment(String txid, Instant paidAt, String idempotencyKey) {
        idempotentOperationExecutor.execute(
                IdempotentOperationExecutor.SYSTEM_SCOPE,
                idempotencyKey,
                OPERATION_WEBHOOK_PAYMENT,
                PixChargeResponse.class,
                () -> executeWebhookPayment(txid, paidAt));
    }

    /**
     * Internal execution of webhook payment processing within a transaction.
     *
     * @param txid the txid.
     * @param paidAt the paidAt.
     * @return the result.
     */
    PixChargeResponse executeWebhookPayment(String txid, Instant paidAt) {
        Timer.Sample sample = Timer.start();
        log.debug("executeWebhookPayment called: txid={}", txid);
        PixChargeResponse result;
        try {
            result =
                    transactionTemplate.execute(
                            status -> {
                                PixCharge charge =
                                        chargeRepository
                                                .findByTxid(txid)
                                                .orElseThrow(
                                                        () -> new PixChargeNotFoundException(txid));
                                log.debug(
                                        "Charge found: txid={}, status={}",
                                        charge.getTxid(),
                                        charge.getStatus());

                                if (charge.getStatus() == PixChargeStatus.PAID) {
                                    log.debug("Charge already PAID: txid={}", txid);
                                    return PixChargeResponse.from(charge);
                                }

                                Account account =
                                        accountRepository
                                                .findById(charge.getAccountId())
                                                .orElseThrow(
                                                        () ->
                                                                new AccountNotFoundException(
                                                                        charge.getAccountId()));

                                charge.markAsPaid(paidAt);
                                chargeRepository.save(charge);

                                account.credit(Money.of(charge.getAmount()));
                                accountRepository.save(account);

                                Transaction transaction =
                                        Transaction.credit(
                                                account.getId(),
                                                Money.brl(charge.getAmount()),
                                                "PIX received; txid: " + txid,
                                                txid);

                                transactionRepository.save(transaction);

                                transactionEventPublisher.schedulePostCommitEvent(transaction);

                                metrics.recordPaymentReceived();

                                log.info(
                                        "PIX payment processed: txid=[{}] account=[{}] amount=[{}]",
                                        txid,
                                        account.getId(),
                                        charge.getAmount());

                                return PixChargeResponse.from(charge);
                            });
        } catch (Exception e) {
            log.error("Webhook payment processing failed for txid={}: {}", txid, e.getMessage(), e);
            throw e;
        }
        sample.stop(pixWebhookTimer);
        return result;
    }

    private String generateTxid() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 26).toUpperCase();
    }
}
