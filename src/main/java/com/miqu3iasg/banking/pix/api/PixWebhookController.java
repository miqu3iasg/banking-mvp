package com.miqu3iasg.banking.pix.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miqu3iasg.banking.auth.config.AuthProperties;
import com.miqu3iasg.banking.pix.gateway.dto.EfiWebhookPayload;
import com.miqu3iasg.banking.pix.metrics.PixMetrics;
import com.miqu3iasg.banking.pix.service.PixService;
import com.miqu3iasg.banking.shared.config.WebhookIpAllowlist;
import com.miqu3iasg.banking.shared.config.WebhookMtlsConfig;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@Slf4j
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@RestController
@RequiredArgsConstructor
public class PixWebhookController {

	private final PixService pixService;
	private final PixMetrics pixMetrics;
	private final ObjectMapper objectMapper;
	private final AuthProperties authProperties;
	private final WebhookIpAllowlist webhookIpAllowlist;

	/**
	 * Registration probe endpoint.
	 * When registering a webhook via PUT /v2/webhook/:chave, Efí sends a test request
	 * to the root URL before appending /pix. This endpoint handles that probe.
	 * Must respond 200 — if it doesn't, webhook registration fails.
	 */
	@PostMapping("/v1/pix/webhook")
	public ResponseEntity<Void> webhookProbe () {
		log.debug("Efí Bank webhook registration probe received");
		return ResponseEntity.ok().build();
	}

	@PostMapping("/v1/pix/webhook/pix")
	public ResponseEntity<Void> receiveWebhook (@RequestBody byte[] rawBody, HttpServletRequest request) {
		log.debug("Webhook received: remoteAddr={}, X-Forwarded-For={}, bodyLength={}, pixService={}",
			request.getRemoteAddr(),
			request.getHeader("X-Forwarded-For"),
			rawBody.length,
			pixService != null ? "not null" : "null");

		String clientIp = resolveClientIp(request);

		if (!webhookIpAllowlist.isAllowed(clientIp)) {
			log.warn("Webhook rejected: unexpected source IP={}", clientIp);

			pixMetrics.recordWebhookRejected("ip_not_allowed");

			return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
		}

		if (authProperties.getSecurity().isWebhookSignatureRequired()) {
			String signatureHeader = authProperties.getSecurity().getWebhookSignatureHeader();
			String signature = request.getHeader(signatureHeader);
			if (signature == null || signature.isEmpty()) {
				log.warn("Webhook rejected: missing signature header={}", signatureHeader);

				pixMetrics.recordWebhookRejected("signature_missing");

				return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
			}
		}

		EfiWebhookPayload payload;

		try {
			payload = objectMapper.readValue(rawBody, EfiWebhookPayload.class);
		} catch (Exception e) {
			log.warn("Failed to parse incoming webhook payload: {}", e.getMessage());

			pixMetrics.recordWebhookRejected("deserialization_failed");

			return ResponseEntity.badRequest().build();
		}

		if (payload.payments() == null || payload.payments().isEmpty()) {
			log.debug("Webhook received with empty payments array; acknowledging with 200");
			return ResponseEntity.ok().build();
		}

		log.debug("Webhook received: {} payment event(s)", payload.payments().size());

		int processed = 0;
		int failed = 0;

		for (var pixEvent : payload.payments()) {
			try {
				String idempotencyKey = "webhook:" + pixEvent.endToEndId();

				pixService.processWebhookPayment(
					pixEvent.txid(),
					Instant.parse(pixEvent.timestamp()),
					idempotencyKey
				);

				processed++;
			} catch (Exception e) {
				failed++;
				log.error("Webhook processing failed for txid={} endToEndId={}", 
					pixEvent.txid(), pixEvent.endToEndId(), e);
				e.printStackTrace();
				pixMetrics.recordWebhookRejected("processing_failed");

				pixMetrics.recordWebhookRejected("processing_failed");
			}
		}

		if (processed > 0) {
			log.debug("Webhook batch processed: {} success, {} failed", processed, failed);
			return ResponseEntity.ok().build();
		}

		log.warn("Webhook batch: all {} payment(s) failed", failed);
		return ResponseEntity.internalServerError().build();
	}

	private String resolveClientIp (HttpServletRequest request) {
		String remoteAddr = request.getRemoteAddr();
		if (isTrustedProxy(remoteAddr)) {
			String xForwardedFor = request.getHeader("X-Forwarded-For");
			if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
				return xForwardedFor.split(",")[0].trim();
			}
		}
		return remoteAddr;
	}

	private boolean isTrustedProxy (String ip) {
		if (ip == null) {
			return false;
		}
		return authProperties.getSecurity().getTrustedProxyIps().contains(ip);
	}
}
