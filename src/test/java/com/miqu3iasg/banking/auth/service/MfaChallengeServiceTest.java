package com.miqu3iasg.banking.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

/** Class MfaChallengeServiceTest. */
class MfaChallengeServiceTest {

    /** The Mfa Challenge Service. */
    private MfaChallengeService mfaChallengeService;

    /** The Redis Template. */
    private StringRedisTemplate redisTemplate;

    /** The valueOps. */
    private ValueOperations<String, String> valueOps;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        mfaChallengeService = new MfaChallengeService(redisTemplate);
    }

    @Test
    void recordCompletedChallengeWhenCalledThenStoresMarkerWithShortTtl() {
        UUID userId = UUID.randomUUID();

        mfaChallengeService.recordCompletedChallenge(userId);

        String key = "mfa:challenge:" + userId;
        verify(redisTemplate).opsForValue();
        verify(valueOps).set(key, "1", 5, TimeUnit.MINUTES);
    }

    @Test
    void hasCompletedChallengeWhenMarkerExistsThenReturnsTrue() {
        UUID userId = UUID.randomUUID();

        String key = "mfa:challenge:" + userId;

        when(redisTemplate.hasKey(key)).thenReturn(true);

        boolean result = mfaChallengeService.hasCompletedChallenge(userId);

        assertThat(result).isTrue();
    }

    @Test
    void hasCompletedChallengeWhenMarkerDoesNotExistThenReturnsFalse() {
        UUID userId = UUID.randomUUID();

        String key = "mfa:challenge:" + userId;

        when(redisTemplate.hasKey(key)).thenReturn(false);

        boolean result = mfaChallengeService.hasCompletedChallenge(userId);

        assertThat(result).isFalse();
    }

    @Test
    void clearChallengeWhenCalledThenRemovesMarker() {
        UUID userId = UUID.randomUUID();

        String key = "mfa:challenge:" + userId;

        mfaChallengeService.clearChallenge(userId);

        verify(redisTemplate).delete(key);
    }
}
