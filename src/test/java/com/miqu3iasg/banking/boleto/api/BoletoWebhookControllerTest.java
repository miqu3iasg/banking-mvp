package com.miqu3iasg.banking.boleto.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miqu3iasg.banking.auth.config.AuthProperties;
import com.miqu3iasg.banking.boleto.gateway.dto.EfiBoletoWebhookPayload;
import com.miqu3iasg.banking.boleto.metrics.BoletoMetrics;
import com.miqu3iasg.banking.boleto.service.BoletoService;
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
 * Tests for {@link BoletoWebhookController}.
 *
 * <h2>Test Conditions</h2>
 *
 * <ul>
 *   <li><b>No external dependencies:</b> All external services ({@link BoletoService}, {@link
 *       ObjectMapper}) are mocked using Mockito.
 *   <li><b>No Redis required:</b> These tests do not require Redis or any external services.
 *   <li><b>Isolation:</b> Each test method mocks all dependencies independently and can run in any
 *       order.
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BoletoWebhookControllerTest {
    /** The Efi Webhook Ip. */
    @Mock private BoletoService boletoService;

    /** The boletoMetrics. */
    @Mock private BoletoMetrics boletoMetrics;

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
    @InjectMocks private BoletoWebhookController controller;

    /** The VALID_IP. */
    private final String VALID_IP = WebhookMtlsConfig.EFI_WEBHOOK_IP;

    /** The Invalid Ip. */
    private final String INVALID_IP = "1.2.3.4";

    /** The Trusted Proxy Ip. */
    private final String TRUSTED_PROXY_IP = "10.0.0.1";

    @Test
    void probeReturnsOk() {
        ResponseEntity<Void> response = controller.webhookProbe();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void paymentRejectsInvalidIpReturnsForbidden() {
        when(request.getRemoteAddr()).thenReturn(INVALID_IP);
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(authProperties.getSecurity()).thenReturn(security);
        when(security.getTrustedProxyIps()).thenReturn(java.util.List.of(TRUSTED_PROXY_IP));
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(INVALID_IP);
        when(webhookIpAllowlist.isAllowed(INVALID_IP)).thenReturn(false);

        ResponseEntity<Void> response = controller.receiveWebhook(new byte[0], request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(boletoMetrics).recordWebhookRejected("ip_not_allowed");
        verifyNoInteractions(boletoService);
    }

    @Test
    void paymentFromTrustedProxyWithSpoofedXForwardedForIsRejected() {
        // Client connects through trusted proxy but spoofs X-Forwarded-For with invalid IP
        when(request.getRemoteAddr()).thenReturn(TRUSTED_PROXY_IP);
        when(request.getHeader("X-Forwarded-For")).thenReturn(INVALID_IP);
        when(authProperties.getSecurity()).thenReturn(security);
        when(security.getTrustedProxyIps()).thenReturn(java.util.List.of(TRUSTED_PROXY_IP));
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(INVALID_IP);
        when(webhookIpAllowlist.isAllowed(INVALID_IP)).thenReturn(false);

        ResponseEntity<Void> response = controller.receiveWebhook(new byte[0], request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(boletoMetrics).recordWebhookRejected("ip_not_allowed");
        verifyNoInteractions(boletoService);
    }

    @Test
    void paymentFromTrustedProxyWithValidXForwardedForIsAccepted() throws Exception {
        when(request.getRemoteAddr()).thenReturn(TRUSTED_PROXY_IP);
        when(request.getHeader("X-Forwarded-For")).thenReturn(VALID_IP);
        when(authProperties.getSecurity()).thenReturn(security);
        when(security.getTrustedProxyIps()).thenReturn(java.util.List.of(TRUSTED_PROXY_IP));
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(VALID_IP);
        when(webhookIpAllowlist.isAllowed(VALID_IP)).thenReturn(true);

        var payload = new EfiBoletoWebhookPayload(123L, Instant.parse("2026-04-19T10:00:00Z"));
        when(objectMapper.readValue(any(byte[].class), eq(EfiBoletoWebhookPayload.class)))
                .thenReturn(payload);

        ResponseEntity<Void> response = controller.receiveWebhook(new byte[0], request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(boletoService)
                .processWebhookPayment(eq(123L), eq(Instant.parse("2026-04-19T10:00:00Z")), any());
    }

    @Test
    void paymentFromDirectClientWithDirectIpIsAllowedWhenInAllowlist() throws Exception {
        // Client connects directly (not through proxy), remoteAddr is the client IP
        when(request.getRemoteAddr()).thenReturn(VALID_IP);
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(authProperties.getSecurity()).thenReturn(security);
        when(security.getTrustedProxyIps()).thenReturn(java.util.List.of(TRUSTED_PROXY_IP));
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(VALID_IP);
        when(webhookIpAllowlist.isAllowed(VALID_IP)).thenReturn(true);

        var payload = new EfiBoletoWebhookPayload(123L, Instant.parse("2026-04-19T10:00:00Z"));
        when(objectMapper.readValue(any(byte[].class), eq(EfiBoletoWebhookPayload.class)))
                .thenReturn(payload);

        ResponseEntity<Void> response = controller.receiveWebhook(new byte[0], request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void paymentWithSignatureRequiredButMissingHeaderIsRejected() throws Exception {
        when(request.getRemoteAddr()).thenReturn(VALID_IP);
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(authProperties.getSecurity()).thenReturn(security);
        when(security.getTrustedProxyIps()).thenReturn(java.util.List.of(TRUSTED_PROXY_IP));
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(VALID_IP);
        when(security.isWebhookSignatureRequired()).thenReturn(true);
        when(security.getWebhookSignatureHeader()).thenReturn("X-Efi-Signature");
        when(webhookIpAllowlist.isAllowed(VALID_IP)).thenReturn(true);

        ResponseEntity<Void> response = controller.receiveWebhook(new byte[0], request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(boletoMetrics).recordWebhookRejected("signature_missing");
        verifyNoInteractions(boletoService);
        verifyNoInteractions(objectMapper);
    }

    @Test
    void paymentRejectsMalformedJsonReturnsBadRequest() throws Exception {
        when(request.getRemoteAddr()).thenReturn(VALID_IP);
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(authProperties.getSecurity()).thenReturn(security);
        when(security.getTrustedProxyIps()).thenReturn(java.util.List.of(TRUSTED_PROXY_IP));
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(VALID_IP);
        when(webhookIpAllowlist.isAllowed(VALID_IP)).thenReturn(true);
        byte[] rawBody = "invalid json".getBytes();
        when(objectMapper.readValue(rawBody, EfiBoletoWebhookPayload.class))
                .thenThrow(new RuntimeException("Parsing failed"));

        ResponseEntity<Void> response = controller.receiveWebhook(rawBody, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(boletoMetrics).recordWebhookRejected("parsing_failed");
        verifyNoInteractions(boletoService);
    }

    @Test
    void paymentCallsServiceWhenRequestIsValid() throws Exception {
        when(request.getRemoteAddr()).thenReturn(VALID_IP);
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(authProperties.getSecurity()).thenReturn(security);
        when(security.getTrustedProxyIps()).thenReturn(java.util.List.of(TRUSTED_PROXY_IP));
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(VALID_IP);
        when(webhookIpAllowlist.isAllowed(VALID_IP)).thenReturn(true);
        byte[] rawBody =
                "{\"providerChargeId\": 123, \"receivedAt\": \"2026-04-19T10:00:00Z\"}".getBytes();
        EfiBoletoWebhookPayload payload =
                new EfiBoletoWebhookPayload(123L, Instant.parse("2026-04-19T10:00:00Z"));

        when(objectMapper.readValue(rawBody, EfiBoletoWebhookPayload.class)).thenReturn(payload);

        ResponseEntity<Void> response = controller.receiveWebhook(rawBody, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(boletoService).processWebhookPayment(eq(123L), eq(payload.receivedAt()), any());
    }
}
