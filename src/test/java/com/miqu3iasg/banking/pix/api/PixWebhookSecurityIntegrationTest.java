package com.miqu3iasg.banking.pix.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miqu3iasg.banking.auth.config.AuthProperties;
import com.miqu3iasg.banking.pix.metrics.PixMetrics;
import com.miqu3iasg.banking.pix.service.PixService;
import com.miqu3iasg.banking.shared.config.WebhookClientIpResolver;
import com.miqu3iasg.banking.shared.config.WebhookIpAllowlist;
import com.miqu3iasg.banking.shared.config.WebhookMtlsConfig;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * Unit tests for PIX webhook signature validation (SEC-003).
 *
 * <p>Verifies that webhook signature validation actually validates the HMAC signature rather than
 * merely checking for header presence. Uses the real {@link PixWebhookController} with mocked
 * external dependencies.
 */
class PixWebhookSecurityIntegrationTest {

    private static final String WEBHOOK_SECRET = "test-webhook-secret-key";

    private PixWebhookController controller;

    @Mock private PixService pixService;

    @Mock private PixMetrics pixMetrics;

    @Mock private ObjectMapper objectMapper;

    @Mock private AuthProperties authProperties;

    @Mock private AuthProperties.Security security;

    @Mock private WebhookClientIpResolver webhookClientIpResolver;

    @Mock private WebhookIpAllowlist webhookIpAllowlist;

    @Mock private WebhookMtlsConfig webhookMtlsConfig;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(authProperties.getSecurity()).thenReturn(security);
        controller =
                new PixWebhookController(
                        pixService,
                        pixMetrics,
                        objectMapper,
                        authProperties,
                        webhookIpAllowlist,
                        webhookClientIpResolver);
    }

    @Nested
    @DisplayName("SEC-003: Webhook signature validation")
    class SignatureValidation {

        private MockHttpServletRequest request(byte[] body, String signatureHeader) {
            MockHttpServletRequest req = new MockHttpServletRequest();
            req.setMethod("POST");
            req.setRequestURI("/v1/pix/webhook/pix");
            req.setServletPath("/v1/pix/webhook/pix");
            req.setContentType(MediaType.APPLICATION_JSON_VALUE);
            req.setContent(body);
            if (signatureHeader != null) {
                req.addHeader("X-Efi-Signature", signatureHeader);
            }
            return req;
        }

        private String computeHmac(byte[] body) {
            try {
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(
                        new SecretKeySpec(
                                WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                byte[] hmac = mac.doFinal(body);
                StringBuilder sb = new StringBuilder(hmac.length * 2);
                for (byte b : hmac) {
                    sb.append(String.format("%02x", b));
                }
                return sb.toString();
            } catch (NoSuchAlgorithmException | InvalidKeyException e) {
                throw new RuntimeException(e);
            }
        }

        private void stubSignatureRequired(boolean required) throws Exception {
            when(security.isWebhookSignatureRequired()).thenReturn(required);
            when(security.getWebhookSignatureHeader()).thenReturn("X-Efi-Signature");
            when(security.getWebhookSignatureSecret()).thenReturn(WEBHOOK_SECRET);
            when(webhookClientIpResolver.resolveClientIp(any()))
                    .thenReturn("127.0.0.1");
            when(webhookIpAllowlist.isAllowed("127.0.0.1")).thenReturn(true);
            when(objectMapper.readValue(
                            any(byte[].class),
                            eq(
                                    com.miqu3iasg.banking.pix.gateway.dto.EfiWebhookPayload.class)))
                    .thenReturn(
                            new com.miqu3iasg.banking.pix.gateway.dto
                                    .EfiWebhookPayload(java.util.List.of()));
        }

        @Test
        @DisplayName("Webhook with missing signature header returns 403 when required")
        void missingSignatureReturns403() throws Exception {
            stubSignatureRequired(true);

            ResponseEntity<Void> response =
                    controller.receiveWebhook(
                            "{}".getBytes(StandardCharsets.UTF_8),
                            request(new byte[0], null));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        @DisplayName("Webhook with forged signature returns 403 when required")
        void forgedSignatureReturns403() throws Exception {
            stubSignatureRequired(true);

            byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
            String forgedSignature = "forged-signature-hex";

            ResponseEntity<Void> response =
                    controller.receiveWebhook(body, request(body, forgedSignature));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        @DisplayName("Webhook with valid HMAC signature returns non-403 when required")
        void validSignatureIsAccepted() throws Exception {
            stubSignatureRequired(true);

            byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
            String validSignature = computeHmac(body);

            ResponseEntity<Void> response =
                    controller.receiveWebhook(body, request(body, validSignature));

            assertThat(response.getStatusCode())
                    .as("Valid HMAC signature should be accepted (not 403)")
                    .isNotEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        @DisplayName("Webhook without signature is accepted when not required")
        void missingSignatureAcceptedWhenNotRequired() throws Exception {
            stubSignatureRequired(false);

            ResponseEntity<Void> response =
                    controller.receiveWebhook(
                            "{}".getBytes(StandardCharsets.UTF_8),
                            request(new byte[0], null));

            assertThat(response.getStatusCode())
                    .as("When signature not required, missing signature should not be blocked")
                    .isNotEqualTo(HttpStatus.FORBIDDEN);
        }
    }
}
