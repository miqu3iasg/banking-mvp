package com.miqu3iasg.banking.auth.security;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import java.time.Duration;
import java.util.Collections;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** Class RedisRateLimiter. */
@Slf4j
@Component
public class RedisRateLimiter {

    /** The Key General. */
    private static final String KEY_GENERAL = "ratelimit:ip:%s:general";

    /** The Key Login. */
    private static final String KEY_LOGIN = "ratelimit:ip:%s:login";

    /** The Key Password Reset. */
    private static final String KEY_PASSWORD_RESET = "ratelimit:ip:%s:password_reset";

    /** The Key. */
    private static final Duration KEY_TTL = Duration.ofHours(2);

    /** The Rate Limit Script. */
    private static final String RATE_LIMIT_SCRIPT =
            """
        /** The Key. */
        local key = KEYS[1]
        /** The Limit. */
        local limit = tonumber(ARGV[1])
        /** The Ttl. */
        local ttl = tonumber(ARGV[2])
        /** The Current. */
        local current = tonumber(redis.call('GET', key) or '0')
        if current < limit then
            redis.call('INCR', key)
            /** The Current. */
            if current == 0 then
                redis.call('EXPIRE', key, ttl)
            end
            return 1
        end
        return 0
        """;

    /** The Redis Template. */
    private final StringRedisTemplate redisTemplate;

    /** The Auth Properties. */
    private final AuthProperties authProperties;

    /** The Fail Open. */
    private final boolean failOpen;

    /** The Rate Limit Script. */
    private final DefaultRedisScript<Long> rateLimitScript;

    public RedisRateLimiter(
            StringRedisTemplate redisTemplateValue, AuthProperties authPropertiesValue) {
        this.redisTemplate = redisTemplateValue;
        this.authProperties = authPropertiesValue;
        this.failOpen = authPropertiesValue.getRedis().isFailOpen();
        this.rateLimitScript = new DefaultRedisScript<>(RATE_LIMIT_SCRIPT, Long.class);
    }

    public boolean tryConsumeGeneral(String ipHash) {
        return tryConsume(
                String.format(KEY_GENERAL, ipHash),
                authProperties.getRateLimit().getRequestsPerMinute(),
                (int) Duration.ofMinutes(1).getSeconds());
    }

    public boolean tryConsumeLogin(String ipHash) {
        return tryConsume(
                String.format(KEY_LOGIN, ipHash),
                authProperties.getRateLimit().getLoginRequestsPerMinute(),
                (int) Duration.ofMinutes(1).getSeconds());
    }

    public boolean tryConsumePasswordReset(String ipHash) {
        return tryConsume(
                String.format(KEY_PASSWORD_RESET, ipHash),
                authProperties.getRateLimit().getPasswordResetPerHour(),
                (int) Duration.ofHours(1).getSeconds());
    }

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

    public void reset(String ipHash) {
        try {
            redisTemplate.delete(String.format(KEY_GENERAL, ipHash));
            redisTemplate.delete(String.format(KEY_LOGIN, ipHash));
            redisTemplate.delete(String.format(KEY_PASSWORD_RESET, ipHash));
        } catch (Exception e) {
            log.warn("Failed to reset rate limit counters for {}: {}", ipHash, e.getMessage());
        }
    }
}
