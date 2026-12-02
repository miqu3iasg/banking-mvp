package com.miqu3iasg.banking.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

/**
 * Tests for {@link LockoutService}.
 *
 * <h2>Test Conditions</h2>
 *
 * <ul>
 *   <li><b>No external dependencies:</b> Redis is mocked using Mockito.
 *   <li><b>Isolation:</b> Each test method mocks all dependencies independently.
 * </ul>
 */
class LockoutServiceTest {

    @Test
    void isRateLimitedWhenRedisUnavailableThenReturnsTrueFailClosed() {
        // Given: Redis throws when reading the counter
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(ops);
        when(ops.get(anyString())).thenThrow(new RuntimeException("Redis connection refused"));

        AuthProperties authProperties = new AuthProperties();
        LockoutService lockoutService =
                new LockoutService(
                        mockUserRepository(),
                        mockLoginAttemptRepository(),
                        redisTemplate,
                        authProperties);

        // When: isRateLimited is called with Redis unavailable
        boolean result = lockoutService.isRateLimited("some-ip-hash");

        // Then: It returns true (fail-closed: block the request)
        assertThat(result).isTrue();
    }

    @Test
    void isRateLimitedWhenRedisAvailableAndBelowLimitThenReturnsFalse() {
        // Given: Redis returns a counter below the limit
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(ops);
        when(ops.get(anyString())).thenReturn("3");

        AuthProperties authProperties = new AuthProperties();
        LockoutService lockoutService =
                new LockoutService(
                        mockUserRepository(),
                        mockLoginAttemptRepository(),
                        redisTemplate,
                        authProperties);

        // When: isRateLimited is called
        boolean result = lockoutService.isRateLimited("some-ip-hash");

        // Then: It returns false (3 < 5 max attempts)
        assertThat(result).isFalse();
    }

    @Test
    void isRateLimitedWhenRedisAvailableAndAtLimitThenReturnsTrue() {
        // Given: Redis returns a counter at the limit
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(ops);
        when(ops.get(anyString())).thenReturn("5");

        AuthProperties authProperties = new AuthProperties();
        LockoutService lockoutService =
                new LockoutService(
                        mockUserRepository(),
                        mockLoginAttemptRepository(),
                        redisTemplate,
                        authProperties);

        // When: isRateLimited is called
        boolean result = lockoutService.isRateLimited("some-ip-hash");

        // Then: It returns true (5 >= 5 max attempts)
        assertThat(result).isTrue();
    }

    // ---- Helpers ----

    private static com.miqu3iasg.banking.auth.repository.UserRepository mockUserRepository() {
        return mock(com.miqu3iasg.banking.auth.repository.UserRepository.class);
    }

    private static com.miqu3iasg.banking.auth.repository.LoginAttemptRepository
            mockLoginAttemptRepository() {
        return mock(com.miqu3iasg.banking.auth.repository.LoginAttemptRepository.class);
    }
}
