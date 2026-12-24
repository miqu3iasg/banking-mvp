package com.miqu3iasg.banking.auth.security;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import java.time.Duration;
import java.util.Collections;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * Redis-backed rate limiter using atomic Lua scripts for thread-safe token bucket implementation.
 *
 * <p>Four independent rate limit buckets per IP:
 *
 * <ul>
 *   <li>General: {@code ratelimit:ip:{hash}:general} (TTL 1 minute)
 *   <li>Login: {@code ratelimit:ip:{hash}:login} (TTL 1 minute)
 *   <li>Password reset: {@code ratelimit:ip:{hash}:password_reset} (TTL 1 hour)
 *   <li>Financial: {@code ratelimit:ip:{hash}:financial} (TTL 1 minute)
 * </ul>
 *
 * <p>The Lua script atomically checks and increments the counter, setting expiry on first request.
 * This avoids race conditions between check-and-increment.
 *
 * <p>Fail-open/closed behavior is configurable via {@code auth.redis.fail-open} (default false for
 * security). If Redis is unavailable and fail-open is false, requests are rejected (fail-closed).
 */
@Slf4j
@Component
public class RedisRateLimiter {

    /** Redis key prefix for general rate limit. */
    private static final String KEY_GENERAL = "ratelimit:ip:%s:general";

    /** Redis key prefix for login rate limit. */
    private static final String KEY_LOGIN = "ratelimit:ip:%s:login";

    /** Redis key prefix for password reset rate limit. */
    private static final String KEY_PASSWORD_RESET = "ratelimit:ip:%s:password_reset";

    /** Redis key prefix for financial rate limit. */
    private static final String KEY_FINANCIAL = "ratelimit:ip:%s:financial";

    /** Key TTL (2 hours, longer than any window to avoid premature expiry). */
    private static final Duration KEY_TTL = Duration.ofHours(2);

    /** Atomic Lua script for check-and-increment with expiry. */
    private static final String RATE_LIMIT_SCRIPT =
            """
        local key = KEYS[1]
        local limit = tonumber(ARGV[1])
        local ttl = tonumber(ARGV[2])
        local current = tonumber(redis.call('GET', key) or '0')
        if current < limit then
            redis.call('INCR', key)
            if current == 0 then
                redis.call('EXPIRE', key, ttl)
            end
            return 1
        end
        return 0
        """;

    /** Redis template for operations. */
    private final StringRedisTemplate redisTemplate;

    /** Rate limit configuration. */
    private final AuthProperties authProperties;

    /** Whether to fail open when Redis is unavailable. */
    private final boolean failOpen;

    /** Compiled Lua script. */
    private final DefaultRedisScript<Long> rateLimitScript;

    /**
     * Creates the rate limiter.
     *
     * @param redisTemplateValue Redis template
     * @param authPropertiesValue configuration with limits and fail-open setting
     */
    public RedisRateLimiter(
            StringRedisTemplate redisTemplateValue, AuthProperties authPropertiesValue) {
        this.redisTemplate = redisTemplateValue;
        this.authProperties = authPropertiesValue;
        this.failOpen = authPropertiesValue.getRedis().isFailOpen();
        this.rateLimitScript = new DefaultRedisScript<>(RATE_LIMIT_SCRIPT, Long.class);
    }

    /**
     * Attempts to consume a general request token for the IP.
     *
     * @param ipHash the hashed client IP
     * @return {@code true} if under limit, {@code false} if exceeded
     */
    public boolean tryConsumeGeneral(String ipHash) {
        return tryConsume(
                String.format(KEY_GENERAL, ipHash),
                authProperties.getRateLimit().getRequestsPerMinute(),
                (int) Duration.ofMinutes(1).getSeconds());
    }

    /**
     * Attempts to consume a login request token for the IP.
     *
     * @param ipHash the hashed client IP
     * @return {@code true} if under limit, {@code false} if exceeded
     */
    public boolean tryConsumeLogin(String ipHash) {
        return tryConsume(
                String.format(KEY_LOGIN, ipHash),
                authProperties.getRateLimit().getLoginRequestsPerMinute(),
                (int) Duration.ofMinutes(1).getSeconds());
    }

    /**
     * Attempts to consume a password reset request token for the IP.
     *
     * @param ipHash the hashed client IP
     * @return {@code true} if under limit, {@code false} if exceeded
     */
    public boolean tryConsumePasswordReset(String ipHash) {
        return tryConsume(
                String.format(KEY_PASSWORD_RESET, ipHash),
                authProperties.getRateLimit().getPasswordResetPerHour(),
                (int) Duration.ofHours(1).getSeconds());
    }

    /**
     * Attempts to consume a financial request token for the IP.
     *
     * @param ipHash the hashed client IP
     * @return {@code true} if under limit, {@code false} if exceeded
     */
    public boolean tryConsumeFinancial(String ipHash) {
        return tryConsume(
                String.format(KEY_FINANCIAL, ipHash),
                authProperties.getRateLimit().getFinancialRequestsPerMinute(),
                (int) Duration.ofMinutes(1).getSeconds());
    }

    /**
     * Generic token consumption using the Lua script.
     *
     * @param key the Redis key
     * @param limit the maximum requests allowed in the window
     * @param ttlSeconds the window TTL in seconds
     * @return {@code true} if consumed, {@code false} if limit exceeded or Redis error
     *     (fail-closed)
     */
    private boolean tryConsume(String key, int limit, int ttlSeconds) {
        try {
            Long result =
                    redisTemplate.execute(
                            rateLimitScript,
                            Collections.singletonList(key),
                            String.valueOf(limit),
                            String.valueOf(ttlSeconds));
            return result != null && result == 1L;
        } catch (Exception e) {
            if (failOpen) {
                log.warn("Redis unavailable for rate limiting — failing open: {}", e.getMessage());
                return true;
            }
            log.error("Redis unavailable for rate limiting — failing closed");
            return false;
        }
    }

    /**
     * Resets all rate limit counters for an IP (test support).
     *
     * @param ipHash the hashed IP
     */
    public void reset(String ipHash) {
        try {
            redisTemplate.delete(String.format(KEY_GENERAL, ipHash));
            redisTemplate.delete(String.format(KEY_LOGIN, ipHash));
            redisTemplate.delete(String.format(KEY_PASSWORD_RESET, ipHash));
            redisTemplate.delete(String.format(KEY_FINANCIAL, ipHash));
        } catch (Exception e) {
            log.warn("Failed to reset rate limit counters for {}: {}", ipHash, e.getMessage());
        }
    }
}
