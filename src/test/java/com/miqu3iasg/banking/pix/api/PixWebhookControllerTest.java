package com.miqu3iasg.banking.pix.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miqu3iasg.banking.auth.config.AuthProperties;
import com.miqu3iasg.banking.pix.gateway.dto.EfiWebhookPayload;
import com.miqu3iasg.banking.pix.metrics.PixMetrics;
import com.miqu3iasg.banking.pix.service.PixService;
import com.miqu3iasg.banking.shared.config.WebhookClientIpResolver;
import com.miqu3iasg.banking.shared.config.WebhookIpAllowlist;
import com.miqu3iasg.banking.shared.config.WebhookMtlsConfig;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Tests for {@link PixWebhookController}.
 *
 * <h2>Test Conditions</h2>
 *
 * <ul>
 *   <li><b>No external dependencies:</b> All external services ({@link PixService}, {@link
 *       ObjectMapper}) are mocked using Mockito.
 *   <li><b>No Redis required:</b> These tests do not require Redis or any external services.
 *   <li><b>Isolation:</b> Each test method mocks all dependencies independently and can run in any
 *       order.
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PixWebhookControllerTest {
    /** The Pix Service. */
    @Mock private PixService pixService;

    /** The pixMetrics. */
    @Mock private PixMetrics pixMetrics;

    /** The objectMapper. */
    @Mock private ObjectMapper objectMapper;

    /** The request. */
    @Mock private HttpServletRequest request;

    /** The authProperties. */
    @Mock private AuthProperties authProperties;

    /** The security. */
    @Mock private AuthProperties.Security security;

    /** The webhookIpAllowlist. */
    @Mock private WebhookIpAllowlist webhookIpAllowlist;

    /** The webhookClientIpResolver. */
    @Mock private WebhookClientIpResolver webhookClientIpResolver;

    /** The controller. */
    @InjectMocks private PixWebhookController controller;

    /** The TRUSTED_PROXY_IP. */
    private final String TRUSTED_PROXY_IP = "10.0.0.1";

    /** The Untrusted Ip. */
    private final String UNTRUSTED_IP = "1.2.3.4";

    /** The Efi Webhook Ip. */
    private final String EFI_WEBHOOK_IP = WebhookMtlsConfig.EFI_WEBHOOK_IP;

    @Test
    void probeReturnsOk() {
        ResponseEntity<Void> response = controller.webhookProbe();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void paymentFromUntrustedClientWithSpoofedXForwardedForIsRejected() {
        // Client connects directly (not through trusted proxy) and spoofs X-Forwarded-For
        when(request.getRemoteAddr()).thenReturn(UNTRUSTED_IP);
        when(request.getHeader("X-Forwarded-For")).thenReturn(EFI_WEBHOOK_IP);
        when(authProperties.getSecurity()).thenReturn(security);
        when(security.getTrustedProxyIps()).thenReturn(java.util.List.of(TRUSTED_PROXY_IP));
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(UNTRUSTED_IP);
        when(webhookIpAllowlist.isAllowed(UNTRUSTED_IP)).thenReturn(false);

        ResponseEntity<Void> response = controller.receiveWebhook(new byte[0], request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(pixMetrics).recordWebhookRejected("ip_not_allowed");
        verifyNoInteractions(pixService);
    }

    @Test
    void paymentFromTrustedProxyWithValidXForwardedForIsAccepted() throws Exception {
        // Client connects through trusted proxy, X-Forwarded-For carries real Efí IP
        when(request.getRemoteAddr()).thenReturn(TRUSTED_PROXY_IP);
        when(request.getHeader("X-Forwarded-For")).thenReturn(EFI_WEBHOOK_IP);
        when(authProperties.getSecurity()).thenReturn(security);
        when(security.getTrustedProxyIps()).thenReturn(java.util.List.of(TRUSTED_PROXY_IP));
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(EFI_WEBHOOK_IP);
        when(webhookIpAllowlist.isAllowed(EFI_WEBHOOK_IP)).thenReturn(true);

        var pixEvent =
                new EfiWebhookPayload.PixEvent(
                        "E1234567820260419100000ABCD",
                        "txid123",
                        "key1",
                        "100.00",
                        Instant.parse("2026-04-19T10:00:00Z").toString(),
                        "payer info",
                        null);
        var payload = new EfiWebhookPayload(java.util.List.of(pixEvent));
        when(objectMapper.readValue(any(byte[].class), eq(EfiWebhookPayload.class)))
                .thenReturn(payload);

        ResponseEntity<Void> response = controller.receiveWebhook(new byte[0], request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verifyNoInteractions(pixMetrics);
        verify(pixService)
                .processWebhookPayment(
                        eq("txid123"), eq(Instant.parse("2026-04-19T10:00:00Z")), any());
    }

    @Test
    void paymentFromDirectClientWithDirectIpIsAllowedWhenInAllowlist() throws Exception {
        // Client connects directly (no proxy), remoteAddr is the client IP
        when(request.getRemoteAddr()).thenReturn(EFI_WEBHOOK_IP);
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(authProperties.getSecurity()).thenReturn(security);
        when(security.getTrustedProxyIps()).thenReturn(java.util.List.of(TRUSTED_PROXY_IP));
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(EFI_WEBHOOK_IP);
        when(webhookIpAllowlist.isAllowed(EFI_WEBHOOK_IP)).thenReturn(true);

        var pixEvent =
                new EfiWebhookPayload.PixEvent(
                        "E1234567820260419100000ABCD",
                        "txid123",
                        "key1",
                        "100.00",
                        Instant.parse("2026-04-19T10:00:00Z").toString(),
                        "payer info",
                        null);
        var payload = new EfiWebhookPayload(java.util.List.of(pixEvent));
        when(objectMapper.readValue(any(byte[].class), eq(EfiWebhookPayload.class)))
                .thenReturn(payload);

        ResponseEntity<Void> response = controller.receiveWebhook(new byte[0], request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void paymentWithSignatureRequiredButMissingHeaderIsRejected() throws Exception {
        // Signature required but header missing
        when(request.getRemoteAddr()).thenReturn(EFI_WEBHOOK_IP);
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(authProperties.getSecurity()).thenReturn(security);
        when(security.getTrustedProxyIps()).thenReturn(java.util.List.of(TRUSTED_PROXY_IP));
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(EFI_WEBHOOK_IP);
        when(security.isWebhookSignatureRequired()).thenReturn(true);
        when(security.getWebhookSignatureHeader()).thenReturn("X-Efi-Signature");
        when(webhookIpAllowlist.isAllowed(EFI_WEBHOOK_IP)).thenReturn(true);

        ResponseEntity<Void> response = controller.receiveWebhook(new byte[0], request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(pixMetrics).recordWebhookRejected("signature_missing");
        verifyNoInteractions(pixService);
        verifyNoInteractions(objectMapper);
    }
}
