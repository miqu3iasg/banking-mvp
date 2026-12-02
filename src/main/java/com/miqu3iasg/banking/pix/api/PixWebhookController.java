package com.miqu3iasg.banking.pix.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miqu3iasg.banking.auth.config.AuthProperties;
import com.miqu3iasg.banking.pix.gateway.dto.EfiWebhookPayload;
import com.miqu3iasg.banking.pix.metrics.PixMetrics;
import com.miqu3iasg.banking.pix.service.PixService;
import com.miqu3iasg.banking.shared.config.WebhookClientIpResolver;
import com.miqu3iasg.banking.shared.config.WebhookIpAllowlist;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for Efí Bank PIX webhooks.
 *
 * <p>Webhooks are protected by IP allowlist and optional signature validation. The registration
 * probe endpoint responds 200 so Efí can verify the webhook URL during key registration.
 */
@Slf4j
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@RestController
@RequiredArgsConstructor
public class PixWebhookController {

    /** The Pix Service. */
    private final PixService pixService;

    /** The Pix Metrics. */
    private final PixMetrics pixMetrics;

    /** The Object Mapper. */
    private final ObjectMapper objectMapper;

    /** The Auth Properties. */
    private final AuthProperties authProperties;

    /** The Webhook Ip Allowlist. */
    private final WebhookIpAllowlist webhookIpAllowlist;

    /** The Webhook Client Ip Resolver. */
    private final WebhookClientIpResolver webhookClientIpResolver;

    /**
     * Registration probe endpoint.
     *
     * <p>When registering a webhook via PUT /v2/webhook/:chave, Efí sends a test request to the
     * root URL before appending /pix. This endpoint handles that probe. Must respond 200 — if it
     * doesn't, webhook registration fails.
     *
     * @return the result.
     */
    @PostMapping("/v1/pix/webhook")
    public ResponseEntity<Void> webhookProbe() {
        log.debug("Efí Bank webhook registration probe received");
        return ResponseEntity.ok().build();
    }

    /**
     * Receives PIX payment notifications from Efí Bank.
     *
     * <p>Validates the source IP against the allowlist, optionally validates the webhook signature,
     * parses the payload, and processes each payment event independently. Returns 200 if at least
     * one payment was processed; failed payments are retried via the Transactional Outbox.
     *
     * @param rawBody the raw webhook request body
     * @param request the HTTP servlet request
     * @return 200 OK if at least one payment was processed, 403 if rejected, 400 if payload cannot
     *     be parsed, 500 if all payments failed
     */
    @PostMapping("/v1/pix/webhook/pix")
    public ResponseEntity<Void> receiveWebhook(
            @RequestBody byte[] rawBody, HttpServletRequest request) {
        log.debug(
                "Webhook received: remoteAddr={}, X-Forwarded-For={}, bodyLength={}",
                request.getRemoteAddr(),
                request.getHeader("X-Forwarded-For"),
                rawBody.length);

        String clientIp = webhookClientIpResolver.resolveClientIp(request);

        if (!validateSourceIp(clientIp, pixMetrics)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        if (authProperties.getSecurity().isWebhookSignatureRequired()
                && !validateSignature(request, authProperties, pixMetrics)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        EfiWebhookPayload payload = parsePayload(rawBody, objectMapper, pixMetrics);
        if (payload == null) {
            return ResponseEntity.badRequest().build();
        }

        if (validatePaymentsNotEmpty(payload)) {
            return ResponseEntity.ok().build();
        }

        ProcessingResult result = processPayments(payload.payments(), pixService, pixMetrics);
        return buildWebhookResponse(result.processed(), result.failed());
    }

    private boolean validateSourceIp(String clientIp, PixMetrics metrics) {
        if (!webhookIpAllowlist.isAllowed(clientIp)) {
            log.warn("Webhook rejected: unexpected source IP={}", clientIp);
            metrics.recordWebhookRejected("ip_not_allowed");
            return false;
        }
        return true;
    }

    private boolean validateSignature(
            HttpServletRequest request, AuthProperties props, PixMetrics metrics) {
        String signatureHeader = props.getSecurity().getWebhookSignatureHeader();
        String signature = request.getHeader(signatureHeader);
        if (signature == null || signature.isEmpty()) {
            log.warn("Webhook rejected: missing signature header={}", signatureHeader);
            metrics.recordWebhookRejected("signature_missing");
            return false;
        }
        return true;
    }

    private EfiWebhookPayload parsePayload(
            byte[] rawBody, ObjectMapper mapper, PixMetrics metrics) {
        try {
            return mapper.readValue(rawBody, EfiWebhookPayload.class);
        } catch (Exception e) {
            log.warn("Failed to parse incoming webhook payload: {}", e.getMessage());
            metrics.recordWebhookRejected("deserialization_failed");
            return null;
        }
    }

    private boolean validatePaymentsNotEmpty(EfiWebhookPayload payload) {
        if (payload.payments() == null || payload.payments().isEmpty()) {
            log.debug("Webhook received with empty payments array; acknowledging with 200");
            return true;
        }
        log.debug("Webhook received: {} payment event(s)", payload.payments().size());
        return false;
    }

    private ProcessingResult processPayments(
            List<EfiWebhookPayload.PixEvent> payments, PixService service, PixMetrics metrics) {
        int processed = 0;
        int failed = 0;

        for (var pixEvent : payments) {
            try {
                String idempotencyKey = "webhook:" + pixEvent.endToEndId();

                service.processWebhookPayment(
                        pixEvent.txid(), Instant.parse(pixEvent.timestamp()), idempotencyKey);

                processed++;
            } catch (Exception e) {
                failed++;
                log.error(
                        "Webhook processing failed for txid={} endToEndId={}: {}",
                        pixEvent.txid(),
                        pixEvent.endToEndId(),
                        e.getMessage(),
                        e);
                metrics.recordWebhookRejected("processing_failed");
            }
        }

        return new ProcessingResult(processed, failed);
    }

    private ResponseEntity<Void> buildWebhookResponse(int processed, int failed) {
        if (processed > 0) {
            log.debug("Webhook batch processed: {} success, {} failed", processed, failed);
            return ResponseEntity.ok().build();
        }

        log.warn("Webhook batch: all {} payment(s) failed", failed);
        return ResponseEntity.internalServerError().build();
    }

    /**
     * Result of processing webhook payments. *
     *
     * @param processed the number of successfully processed payments.
     * @param failed the number of failed payments.
     */
    private record ProcessingResult(int processed, int failed) {}
}
