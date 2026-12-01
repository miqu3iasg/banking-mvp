package com.miqu3iasg.banking.shared.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * Tests for {@link WebhookClientIpResolver}.
 *
 * <p>{@code X-Forwarded-For} is only honoured when the direct connection ({@code remoteAddr})
 * originates from a configured trusted proxy. Otherwise {@code remoteAddr} is used, preventing IP
 * spoofing by clients (ADR-008).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WebhookClientIpResolverTest {

    /** The Auth Properties. */
    @Mock private AuthProperties authProperties;

    @Mock private AuthProperties.Security security;

    @Mock private HttpServletRequest request;

    private WebhookClientIpResolver resolver(List<String> trustedProxyIps) {
        when(authProperties.getSecurity()).thenReturn(security);
        when(security.getTrustedProxyIps()).thenReturn(trustedProxyIps);
        return new WebhookClientIpResolver(authProperties);
    }

    @Test
    void returnsRemoteAddr_whenNotTrustedProxy() {
        when(request.getRemoteAddr()).thenReturn("203.0.113.5");

        String ip = resolver(List.of()).resolveClientIp(request);

        assertThat(ip).isEqualTo("203.0.113.5");
    }

    @Test
    void returnsFirstXForwardedFor_whenBehindTrustedProxy() {
        when(request.getRemoteAddr()).thenReturn("10.0.0.1");
        when(request.getHeader("X-Forwarded-For")).thenReturn("203.0.113.5, 198.51.100.2");

        String ip = resolver(List.of("10.0.0.1")).resolveClientIp(request);

        assertThat(ip).isEqualTo("203.0.113.5");
    }

    @Test
    void returnsRemoteAddr_whenTrustedProxyButNoXForwardedFor() {
        when(request.getRemoteAddr()).thenReturn("10.0.0.1");
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);

        String ip = resolver(List.of("10.0.0.1")).resolveClientIp(request);

        assertThat(ip).isEqualTo("10.0.0.1");
    }

    @Test
    void returnsRemoteAddr_whenRemoteAddrIsNull() {
        when(request.getRemoteAddr()).thenReturn(null);

        String ip = resolver(List.of("10.0.0.1")).resolveClientIp(request);

        assertThat(ip).isNull();
    }

    @Test
    void ignoresEmptyXForwardedFor_whenBehindTrustedProxy() {
        when(request.getRemoteAddr()).thenReturn("10.0.0.1");
        when(request.getHeader("X-Forwarded-For")).thenReturn("");

        String ip = resolver(List.of("10.0.0.1")).resolveClientIp(request);

        assertThat(ip).isEqualTo("10.0.0.1");
    }
}
