package com.miqu3iasg.banking.auth.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

/** Class TokenBlacklistServiceFailClosedTest. */
class TokenBlacklistServiceFailClosedTest {

    /** The Blacklist Service. */
    private RedisConfig.TokenBlacklistService blacklistService;

    /** The Redis Template. */
    private StringRedisTemplate redisTemplate;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);

        AuthProperties authProperties = new AuthProperties();
        AuthProperties.Redis redisProps = new AuthProperties.Redis();
        redisProps.setFailOpen(false);
        authProperties.setRedis(redisProps);

        blacklistService = new RedisConfig.TokenBlacklistService(redisTemplate, authProperties);
    }

    @Test
    void isBlacklistedWhenRedisUnavailableThenReturnsTrueFailClosed() {
        when(redisTemplate.hasKey("auth:token:blacklist:some-jti"))
                .thenThrow(new RuntimeException("Redis connection refused"));

        boolean result = blacklistService.isBlacklisted("some-jti");

        assertThat(result).isTrue();
    }

    @Test
    void isBlacklistedWhenTokenNotBlacklistedThenReturnsFalse() {
        when(redisTemplate.hasKey("auth:token:blacklist:some-jti")).thenReturn(false);

        boolean result = blacklistService.isBlacklisted("some-jti");

        assertThat(result).isFalse();
    }

    @Test
    void isBlacklistedWhenTokenBlacklistedThenReturnsTrue() {
        when(redisTemplate.hasKey("auth:token:blacklist:some-jti")).thenReturn(true);

        boolean result = blacklistService.isBlacklisted("some-jti");

        assertThat(result).isTrue();
    }

    @Test
    void blacklistTokenWhenRedisUnavailableThenLogsWarningAndDoesNotThrow() {
        when(redisTemplate.opsForValue())
                .thenThrow(new RuntimeException("Redis connection refused"));

        assertThatNoException()
                .isThrownBy(
                        () ->
                                blacklistService.blacklistToken(
                                        "some-jti", java.time.Duration.ofSeconds(3600)));
    }
}
