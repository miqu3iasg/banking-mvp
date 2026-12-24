package com.miqu3iasg.banking.auth.security;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Spring Security filter for IP-based rate limiting on auth endpoints.
 *
 * <p>Applies three tiers of rate limiting using {@link RedisRateLimiter}:
 *
 * <ul>
 *   <li>General: all requests (configurable requests/minute)
 *   <li>Login: {@code /api/v1/auth/login} (stricter limit)
 *   <li>Password reset: {@code /api/v1/auth/password/reset} (hourly limit)
 * </ul>
 *
 * <p>Client IP resolution respects trusted proxies: if the request comes from a configured trusted
 * proxy IP, the {@code X-Forwarded-For} header is used (first value). This prevents header
 * spoofing. {@code 0.0.0.0/0} is explicitly rejected as a trusted proxy.
 *
 * <p>Excludes actuator, swagger, and API docs paths from rate limiting.
 */
@Slf4j
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    /** Redis-backed rate limiter. */
    private final RedisRateLimiter redisRateLimiter;

    /** Set of trusted proxy IPs for X-Forwarded-For resolution. */
    private final Set<String> trustedProxyIps;

    /**
     * Creates the rate limiting filter.
     *
     * @param redisRateLimiterValue the rate limiter
     * @param authProperties configuration including trusted proxy IPs
     * @throws IllegalArgumentException if {@code 0.0.0.0/0} is in trusted proxies
     */
    public RateLimitingFilter(
            RedisRateLimiter redisRateLimiterValue, AuthProperties authProperties) {
        this.redisRateLimiter = redisRateLimiterValue;
        Set<String> configuredProxies =
                authProperties.getSecurity() != null
                                && authProperties.getSecurity().getTrustedProxyIps() != null
                        ? Set.copyOf(authProperties.getSecurity().getTrustedProxyIps())
                        : Set.of();

        if (configuredProxies.contains("0.0.0.0/0")) {
            throw new IllegalArgumentException(
                    "0.0.0.0/0 is not allowed as a trusted proxy — it would trust all client IPs and allow header spoofing");
        }

        this.trustedProxyIps = Set.copyOf(configuredProxies);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String clientIp = getClientIp(request);

        if (!redisRateLimiter.tryConsumeGeneral(clientIp)) {
            log.warn("General rate limit exceeded from IP: {}", clientIp);
            sendRateLimitResponse(response, "Too many requests. Please try again later.");
            return;
        }

        String path = request.getServletPath();
        if (path.equals("/api/v1/auth/login")) {
            if (!redisRateLimiter.tryConsumeLogin(clientIp)) {
                log.warn("Login rate limit exceeded from IP: {}", clientIp);
                sendRateLimitResponse(response, "Too many login attempts. Please try again later.");
                return;
            }
        } else if (path.equals("/api/v1/auth/password/reset")) {
            if (!redisRateLimiter.tryConsumePasswordReset(clientIp)) {
                log.warn("Password reset rate limit exceeded from IP: {}", clientIp);
                sendRateLimitResponse(
                        response, "Too many password reset requests. Please try again later.");
                return;
            }
        } else if (isFinancialEndpoint(path)) {
            if (!redisRateLimiter.tryConsumeFinancial(clientIp)) {
                log.warn("Financial rate limit exceeded from IP: {}", clientIp);
                sendRateLimitResponse(
                        response, "Too many financial requests. Please try again later.");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Resolves the client IP, using X-Forwarded-For if the request comes from a trusted proxy.
     *
     * @param request the HTTP request
     * @return the client IP address
     */
    private String getClientIp(HttpServletRequest request) {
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
     * Checks if an IP is in the trusted proxy set.
     *
     * @param ip the IP to check
     * @return {@code true} if trusted
     */
    private boolean isTrustedProxy(String ip) {
        return trustedProxyIps.contains(ip);
    }

    /**
     * Sends a 429 Too Many Requests JSON response.
     *
     * @param response the HTTP response
     * @param message the error message
     * @throws IOException if writing fails
     */
    private void sendRateLimitResponse(HttpServletResponse response, String message)
            throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType("application/json");
        response.getWriter()
                .write(
                        String.format(
                                "{\"code\":\"RATE_001\",\"message\":\"%s\",\"status\":429}",
                                message));
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.startsWith("/actuator/")
                || path.startsWith("/swagger-ui/")
                || path.startsWith("/v3/api-docs/");
    }

    /**
     * Resets rate limit counters for an IP (test support).
     *
     * @param ipHash the IP hash to reset
     */
    public void resetForTesting(String ipHash) {
        redisRateLimiter.reset(ipHash);
    }

    /**
     * Checks whether the request path is a financial endpoint that should be rate limited.
     *
     * @param path the servlet path
     * @return {@code true} if the path is a financial endpoint
     */
    private boolean isFinancialEndpoint(String path) {
        return path.startsWith("/transactions/")
                || path.startsWith("/pix/")
                || path.startsWith("/boletos")
                || path.startsWith("/accounts/");
    }
}
