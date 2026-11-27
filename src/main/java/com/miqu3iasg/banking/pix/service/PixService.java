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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.observation.annotation.Observed;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@Service
public class PixService {
	private static final String OPERATION_CREATE_CHARGE = "PIX_CREATE_CHARGE";
	private static final String OPERATION_WEBHOOK_PAYMENT = "PIX_WEBHOOK_PAYMENT";

	private final PixChargeRepository chargeRepository;
	private final PixKeyRepository keyRepository;
	private final AccountRepository accountRepository;
	private final TransactionRepository transactionRepository;
	private final PixGateway pixGateway;
	private final IdempotentOperationExecutor idempotentOperationExecutor;
	private final TransactionEventPublisher transactionEventPublisher;
	private final PixMetrics metrics;
	private final EfiPixProperties efiPixProperties;
	private final TransactionTemplate transactionTemplate;
	private final Timer pixChargeTimer;
	private final Timer pixWebhookTimer;

	public PixService (
		PixChargeRepository chargeRepository,
		PixKeyRepository keyRepository,
		AccountRepository accountRepository,
		TransactionRepository transactionRepository,
		PixGateway pixGateway,
		IdempotentOperationExecutor idempotentOperationExecutor,
		TransactionEventPublisher transactionEventPublisher,
		PixMetrics metrics,
		EfiPixProperties efiPixProperties,
		PlatformTransactionManager transactionManager,
		MeterRegistry meterRegistry
	) {
		this.chargeRepository = chargeRepository;
		this.keyRepository = keyRepository;
		this.accountRepository = accountRepository;
		this.transactionRepository = transactionRepository;
		this.pixGateway = pixGateway;
		this.idempotentOperationExecutor = idempotentOperationExecutor;
		this.transactionEventPublisher = transactionEventPublisher;
		this.metrics = metrics;
		this.efiPixProperties = efiPixProperties;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
		this.pixChargeTimer = Timer.builder("pix.charge.timer")
			.description("PIX charge creation processing time")
			.register(meterRegistry);
		this.pixWebhookTimer = Timer.builder("pix.webhook.timer")
			.description("PIX webhook payment processing time")
			.register(meterRegistry);
	}

	@Observed(name = "pix.create-charge", contextualName = "PixService.createCharge")
	public PixChargeResponse createCharge (
		UUID accountId,
		UUID userId,
		CreatePixChargeRequest request,
		String idempotencyKey
	) {
		return idempotentOperationExecutor.execute(
			idempotencyKey,
			OPERATION_CREATE_CHARGE,
			PixChargeResponse.class,
			() -> executeCreateCharge(accountId, userId, request, idempotencyKey)
		);
	}

	PixChargeResponse executeCreateCharge (
		UUID accountId,
		UUID userId,
		CreatePixChargeRequest request,
		String idempotencyKey
	) {
		Timer.Sample sample = Timer.start();
		PixChargeResponse result = transactionTemplate.execute(status -> {
			Account account = accountRepository.findById(accountId)
				.filter(a -> a.getCreatedBy() != null && a.getCreatedBy().equals(userId))
				.orElseThrow(() -> new AccountNotFoundException(accountId));

			String activeKey = keyRepository
				.findByAccountIdAndStatus(accountId, PixKeyStatus.ACTIVE)
				.stream()
				.findFirst()
				.map(PixKey::getValue)
				.orElseThrow(() -> new PixKeyNotFoundException(
					"No active PIX key found for accountId=[%s]".formatted(accountId)
				));

			String txid = generateTxid();

			PixCharge charge = PixCharge.create(
				accountId,
				request.amount(),
				request.payerName(),
				request.payerCpfCnpj(),
				txid,
				efiPixProperties.chargeExpiresInSeconds()
			);

			PixChargeRequest gatewayRequest = PixChargeRequest
				.from(charge, activeKey, efiPixProperties.chargeExpiresInSeconds());

			PixChargeCreationResponse gatewayResponse = metrics
				.timeChargeCreation(() -> pixGateway.createCharge(gatewayRequest));

			charge.enrichWithProviderData(
				gatewayResponse.txid(),
				gatewayResponse.location(),
				gatewayResponse.copyPaste()
			);

			chargeRepository.save(charge);

			log.info("PIX charge created: txid=[{}] account=[{}] amount=[{}]",
				txid,
				accountId,
				request.amount());

			return PixChargeResponse.from(charge);
		});
		sample.stop(pixChargeTimer);
		return result;
	}

	@Transactional(readOnly = true)
	@Observed(name = "pix.get-charge", contextualName = "PixService.getCharge")
	public PixChargeResponse getCharge (String txid, UUID accountId, UUID userId) {
		return chargeRepository.findByTxid(txid)
			.filter(c -> c.getAccountId().equals(accountId))
			.map(charge -> {
				Account account = accountRepository.findById(charge.getAccountId())
					.orElseThrow(() -> new PixChargeNotFoundException(txid));
				if (!account.getCreatedBy().equals(userId)) {
					throw new PixChargeNotFoundException(txid);
				}
				return PixChargeResponse.from(charge);
			})
			.orElseThrow(() -> new PixChargeNotFoundException(txid));
	}

	@Transactional
	@Observed(name = "pix.cancel-charge", contextualName = "PixService.cancelCharge")
	public void cancelCharge (String txid, UUID accountId, UUID userId) {
		var charge = chargeRepository.findByTxid(txid)
			.filter(c -> c.getAccountId().equals(accountId))
			.orElseThrow(() -> new PixChargeNotFoundException(txid));

		if (charge.isCancelled()) return;

		Account account = accountRepository.findById(charge.getAccountId())
			.orElseThrow(() -> new PixChargeNotFoundException(txid));
		if (!account.getCreatedBy().equals(userId)) {
			throw new PixChargeNotFoundException(txid);
		}

		pixGateway.cancelCharge(txid);

		charge.cancel();
		chargeRepository.save(charge);

		log.info("PIX charge cancelled: txid={} accountId={}", txid, accountId);
	}

	@Transactional
	@Observed(name = "pix.process-webhook-payment", contextualName = "PixService.processWebhookPayment")
	public void processWebhookPayment (String txid, Instant paidAt, String idempotencyKey) {
		idempotentOperationExecutor.execute(
			idempotencyKey,
			OPERATION_WEBHOOK_PAYMENT,
			PixChargeResponse.class,
			() -> executeWebhookPayment(txid, paidAt)
		);
	}

	PixChargeResponse executeWebhookPayment (String txid, Instant paidAt) {
		Timer.Sample sample = Timer.start();
		log.debug("executeWebhookPayment called: txid={}", txid);
		PixChargeResponse result;
		try {
			result = transactionTemplate.execute(status -> {
				PixCharge charge = chargeRepository.findByTxid(txid)
					.orElseThrow(() -> new PixChargeNotFoundException(txid));
				log.debug("Charge found: txid={}, status={}", charge.getTxid(), charge.getStatus());

				// Idempotency: if charge is already PAID, skip processing
				if (charge.getStatus() == PixChargeStatus.PAID) {
					log.debug("Charge already PAID: txid={}", txid);
					return PixChargeResponse.from(charge);
				}

				Account account = accountRepository.findById(charge.getAccountId())
					.orElseThrow(() -> new AccountNotFoundException(charge.getAccountId()));

				charge.markAsPaid(paidAt);
				chargeRepository.save(charge);

				account.credit(Money.of(charge.getAmount()));
				accountRepository.save(account);

				Transaction transaction = Transaction.credit(
					account.getId(),
					Money.brl(charge.getAmount()),
					"PIX received; txid: " + txid,
					txid
				);

				transactionRepository.save(transaction);

				transactionEventPublisher.schedulePostCommitEvent(transaction);

				metrics.recordPaymentReceived();

				log.info("PIX payment processed: txid=[{}] account=[{}] amount=[{}]",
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

	private String generateTxid () {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 26).toUpperCase();
	}
}
