package com.miqu3iasg.banking.shared.config;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * Resolves the client IP of an incoming webhook request.
 *
 * <p>{@code X-Forwarded-For} is only honoured when the direct connection ({@code remoteAddr})
 * originates from a configured trusted proxy. Otherwise {@code remoteAddr} is used, preventing IP
 * spoofing by clients (ADR-008).
 */
@Component
public class WebhookClientIpResolver {

    /** The Auth Properties. */
    private final AuthProperties authProperties;

    /**
     * Constructs a WebhookClientIpResolver.
     *
     * @param authProperties the authentication properties, never {@code null}
     */
    public WebhookClientIpResolver(AuthProperties authProperties) {
        this.authProperties = authProperties;
    }

    /**
     * Resolves the client IP from the given request.
     *
     * @param request the HTTP servlet request, never {@code null}
     * @return the resolved client IP address
     */
    public String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (isTrustedProxy(remoteAddr)) {
            String xForwardedFor = request.getHeader("X-Forwarded-For");
            if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
                return xForwardedFor.split(",")[0].trim();
            }
        }
        return remoteAddr;
    }

    private boolean isTrustedProxy(String ip) {
        if (ip == null) {
            return false;
        }
        return authProperties.getSecurity().getTrustedProxyIps().contains(ip);
    }
}
