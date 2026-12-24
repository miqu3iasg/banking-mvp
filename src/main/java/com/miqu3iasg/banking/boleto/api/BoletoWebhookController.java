package com.miqu3iasg.banking.boleto.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miqu3iasg.banking.auth.config.AuthProperties;
import com.miqu3iasg.banking.boleto.gateway.dto.EfiBoletoWebhookPayload;
import com.miqu3iasg.banking.boleto.metrics.BoletoMetrics;
import com.miqu3iasg.banking.boleto.service.BoletoService;
import com.miqu3iasg.banking.shared.config.WebhookClientIpResolver;
import com.miqu3iasg.banking.shared.config.WebhookIpAllowlist;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for Efí Bank boleto webhooks.
 *
 * <p>Webhooks are protected by IP allowlist and optional signature validation. The registration
 * probe endpoint responds 200 so Efí can verify the webhook URL during configuration.
 */
@Slf4j
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@RestController
@RequiredArgsConstructor
@Tag(
        name = "Boleto Webhook",
        description = "Endpoints for receiving payment notifications from Efí Bank")
/** Class BoletoWebhookController. */
public class BoletoWebhookController {

    /** The Boleto Service. */
    private final BoletoService boletoService;

    /** The Boleto Metrics. */
    private final BoletoMetrics boletoMetrics;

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
     * <p>Efí sends a test request to the root URL before appending the event path. Must respond 200
     * OK for registration to succeed.
     *
     * @return the result.
     */
    @Operation(
            summary = "Webhook probe",
            description = "Used by Efí Bank to verify the webhook URL during registration")
    @ApiResponse(responseCode = "200", description = "Registration probe successful")
    @PostMapping("/v1/boleto/webhook")
    public ResponseEntity<Void> webhookProbe() {
        log.debug("Efí Bank boleto webhook registration probe received");
        return ResponseEntity.ok().build();
    }

    /**
     * Main payment notification endpoint.
     *
     * <p>Validates the source IP against the allowlist, optionally validates the webhook signature,
     * parses the payload, and processes the payment. Validates the payment status with the provider
     * before crediting the account.
     *
     * @param rawBody the raw webhook request body
     * @param request the HTTP servlet request
     * @return 200 OK if processed, 403 if rejected, 400 if payload cannot be parsed, 500 if
     *     processing fails
     */
    @Operation(
            summary = "Receive boleto payment notification",
            description = "Processes payment events sent by Efí Bank")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Notification processed successfully"),
        @ApiResponse(responseCode = "400", description = "Malformed payload"),
        @ApiResponse(responseCode = "403", description = "Invalid source IP"),
        @ApiResponse(responseCode = "500", description = "Internal processing error")
    })
    @PostMapping("/v1/boleto/webhook/payment")
    public ResponseEntity<Void> receiveWebhook(
            @RequestBody byte[] rawBody, HttpServletRequest request) {
        String clientIp = webhookClientIpResolver.resolveClientIp(request);

        if (!webhookIpAllowlist.isAllowed(clientIp)) {
            log.warn("Boleto webhook rejected: unexpected source IP={}", clientIp);
            boletoMetrics.recordWebhookRejected("ip_not_allowed");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        if (authProperties.getSecurity().isWebhookSignatureRequired()) {
            if (!validateSignature(rawBody, request, authProperties, boletoMetrics)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
        }

        EfiBoletoWebhookPayload payload;
        try {
            payload = objectMapper.readValue(rawBody, EfiBoletoWebhookPayload.class);
        } catch (Exception e) {
            log.warn("Failed to parse boleto webhook payload: {}", e.getMessage());
            boletoMetrics.recordWebhookRejected("parsing_failed");
            return ResponseEntity.badRequest().build();
        }

        try {
            String idempotencyKey = "webhook:boleto:" + payload.providerChargeId();
            boletoService.processWebhookPayment(
                    payload.providerChargeId(), payload.receivedAt(), idempotencyKey);
        } catch (Exception e) {
            log.error(
                    "Boleto webhook processing failed for chargeId={}",
                    payload.providerChargeId(),
                    e);
            boletoMetrics.recordWebhookRejected("processing_failed");
            return ResponseEntity.internalServerError().build();
        }

        return ResponseEntity.ok().build();
    }

    private boolean validateSignature(
            byte[] rawBody,
            HttpServletRequest request,
            AuthProperties props,
            BoletoMetrics metrics) {
        String signatureHeader = props.getSecurity().getWebhookSignatureHeader();
        String signature = request.getHeader(signatureHeader);
        String secret = props.getSecurity().getWebhookSignatureSecret();
        if (signature == null || signature.isEmpty()) {
            log.warn("Boleto webhook rejected: missing signature header={}", signatureHeader);
            metrics.recordWebhookRejected("signature_missing");
            return false;
        }
        if (secret == null || secret.isBlank()) {
            log.warn(
                    "Boleto webhook rejected: webhook signature required but no secret configured");
            metrics.recordWebhookRejected("signature_secret_missing");
            return false;
        }

        String expected = computeHmacSha256(secret, rawBody);
        String provided = signature;
        if (provided.startsWith("sha256=")) {
            provided = provided.substring(7);
        }

        if (!constantTimeEquals(expected, provided)) {
            log.warn("Boleto webhook rejected: invalid signature");
            metrics.recordWebhookRejected("signature_invalid");
            return false;
        }
        return true;
    }

    private static String computeHmacSha256(String secret, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return bytesToHex(mac.doFinal(data));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new RuntimeException("HMAC-SHA256 not available", e);
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        if (a.length() != b.length()) {
            return false;
        }
        int result = 0;
        for (int i = 0; i < a.length(); i++) {
            result |= a.charAt(i) ^ b.charAt(i);
        }
        return result == 0;
    }
}
