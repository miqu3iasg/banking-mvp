package com.miqu3iasg.banking.auth.service;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Records short-lived MFA challenge completion markers per user.
 *
 * <p>When a user with {@code requiresMfa=true} successfully completes a TOTP challenge, a marker is
 * stored in Redis with a short TTL. The {@link
 * com.miqu3iasg.banking.auth.security.JwtAuthenticationFilter} checks this marker before allowing
 * access to protected endpoints, ensuring MFA is actually enforced rather than merely decorative.
 */
@Service
public class MfaChallengeService {

    /** The Challenge Prefix. */
    private static final String CHALLENGE_PREFIX = "mfa:challenge:";

    /** The Challenge Minutes. */
    private static final long CHALLENGE_TTL_MINUTES = 5;

    /** The Redis Template. */
    private final StringRedisTemplate redisTemplate;

    public MfaChallengeService(StringRedisTemplate redisTemplateValue) {
        this.redisTemplate = redisTemplateValue;
    }

    /**
     * Records that the user has completed an MFA challenge. The marker expires after {@link
     * #CHALLENGE_TTL_MINUTES} minutes.
     *
     * @param userId the user who completed the MFA challenge
     */
    public void recordCompletedChallenge(UUID userId) {
        String key = CHALLENGE_PREFIX + userId;
        redisTemplate.opsForValue().set(key, "1", CHALLENGE_TTL_MINUTES, TimeUnit.MINUTES);
    }

    /**
     * Checks whether the user has a valid (non-expired) MFA challenge marker.
     *
     * @param userId the user to check
     * @return {@code true} if the user completed an MFA challenge within the TTL
     */
    public boolean hasCompletedChallenge(UUID userId) {
        String key = CHALLENGE_PREFIX + userId;

        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    /**
     * Removes the MFA challenge marker for the user. Called after the marker has been consumed
     * (e.g., after accessing a protected endpoint).
     *
     * @param userId the user whose marker should be removed
     */
    public void clearChallenge(UUID userId) {
        String key = CHALLENGE_PREFIX + userId;
        redisTemplate.delete(key);
    }
}
