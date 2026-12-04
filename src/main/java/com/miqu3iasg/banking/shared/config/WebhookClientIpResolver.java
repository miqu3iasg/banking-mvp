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
 *
 * <p>Only the first comma-separated {@code X-Forwarded-For} entry is returned. When {@code
 * remoteAddr} is {@code null}, the resolver returns {@code null} and the caller's allowlist check
 * rejects the request.
 */
@Component
public class WebhookClientIpResolver {

    /** Supplies the trusted-proxy IP list from {@code auth.security.trusted-proxy-ips}. */
    private final AuthProperties authProperties;

    /**
     * Constructs a WebhookClientIpResolver.
     *
     * @param authPropertiesValue configuration holding the trusted proxy list
     */
    public WebhookClientIpResolver(AuthProperties authPropertiesValue) {
        this.authProperties = authPropertiesValue;
    }

    /**
     * Resolves the client IP from the given request.
     *
     * <p>If {@code remoteAddr} is a trusted proxy and {@code X-Forwarded-For} is present and
     * non-empty, the first forwarded entry (trimmed) is returned. In every other case the raw
     * {@code remoteAddr} is returned unchanged.
     *
     * @param request the HTTP servlet request, never {@code null}
     * @return the resolved client IP, or {@code null} when {@code remoteAddr} is null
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

    /**
     * Checks whether the direct peer is a configured trusted proxy.
     *
     * @param ip the {@code remoteAddr} value
     * @return {@code true} if the IP is in the trusted-proxy list
     */
    private boolean isTrustedProxy(String ip) {
        if (ip == null) {
            return false;
        }
        return authProperties.getSecurity().getTrustedProxyIps().contains(ip);
    }
}
