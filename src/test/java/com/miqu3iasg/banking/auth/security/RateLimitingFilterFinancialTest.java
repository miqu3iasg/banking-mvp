package com.miqu3iasg.banking.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import com.miqu3iasg.banking.shared.config.WebhookClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Unit tests for {@link RateLimitingFilter} financial endpoint rate limiting (SEC-008).
 *
 * <p>Verifies that financial endpoints are rate limited per IP.
 */
class RateLimitingFilterFinancialTest {

    private RateLimitingFilter filter;

    @Mock private RedisRateLimiter redisRateLimiter;

    @Mock private AuthProperties authProperties;

    @Mock private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        filter = new RateLimitingFilter(redisRateLimiter, authProperties);
    }

    @Test
    @DisplayName("SEC-008: Financial endpoint is rate limited")
    void financialEndpointRateLimited() throws Exception {
        // Given: rate limit exceeded for financial endpoint
        when(redisRateLimiter.tryConsumeGeneral("127.0.0.1")).thenReturn(true);
        when(redisRateLimiter.tryConsumeFinancial("127.0.0.1")).thenReturn(false);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setRequestURI("/transactions/deposit");
        request.setServletPath("/transactions/deposit");
        request.setRemoteAddr("127.0.0.1");

        MockHttpServletResponse response = new MockHttpServletResponse();

        // When: filter processes the request
        filter.doFilterInternal(request, response, filterChain);

        // Then: 429 Too Many Requests
        assertThat(response.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("SEC-008: Non-financial endpoint is not financially rate limited")
    void nonFinancialEndpointNotFinanciallyRateLimited() throws Exception {
        // Given: general rate limit passes, financial not consulted for non-financial path
        when(redisRateLimiter.tryConsumeGeneral("127.0.0.1")).thenReturn(true);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setRequestURI("/api/v1/auth/me");
        request.setServletPath("/api/v1/auth/me");
        request.setRemoteAddr("127.0.0.1");

        MockHttpServletResponse response = new MockHttpServletResponse();

        // When: filter processes the request
        filter.doFilterInternal(request, response, filterChain);

        // Then: request proceeds (not blocked by financial rate limit)
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("SEC-008: PIX endpoint is rate limited")
    void pixEndpointRateLimited() throws Exception {
        // Given: rate limit exceeded for financial endpoint
        when(redisRateLimiter.tryConsumeGeneral("127.0.0.1")).thenReturn(true);
        when(redisRateLimiter.tryConsumeFinancial("127.0.0.1")).thenReturn(false);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setRequestURI("/pix/accounts/123/charges");
        request.setServletPath("/pix/accounts/123/charges");
        request.setRemoteAddr("127.0.0.1");

        MockHttpServletResponse response = new MockHttpServletResponse();

        // When: filter processes the request
        filter.doFilterInternal(request, response, filterChain);

        // Then: 429 Too Many Requests
        assertThat(response.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("SEC-008: Boleto endpoint is rate limited")
    void boletoEndpointRateLimited() throws Exception {
        // Given: rate limit exceeded for financial endpoint
        when(redisRateLimiter.tryConsumeGeneral("127.0.0.1")).thenReturn(true);
        when(redisRateLimiter.tryConsumeFinancial("127.0.0.1")).thenReturn(false);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setRequestURI("/boletos");
        request.setServletPath("/boletos");
        request.setRemoteAddr("127.0.0.1");

        MockHttpServletResponse response = new MockHttpServletResponse();

        // When: filter processes the request
        filter.doFilterInternal(request, response, filterChain);

        // Then: 429 Too Many Requests
        assertThat(response.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("SEC-008: Account endpoint is rate limited")
    void accountEndpointRateLimited() throws Exception {
        // Given: rate limit exceeded for financial endpoint
        when(redisRateLimiter.tryConsumeGeneral("127.0.0.1")).thenReturn(true);
        when(redisRateLimiter.tryConsumeFinancial("127.0.0.1")).thenReturn(false);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setRequestURI("/accounts/123/block");
        request.setServletPath("/accounts/123/block");
        request.setRemoteAddr("127.0.0.1");

        MockHttpServletResponse response = new MockHttpServletResponse();

        // When: filter processes the request
        filter.doFilterInternal(request, response, filterChain);

        // Then: 429 Too Many Requests
        assertThat(response.getStatus()).isEqualTo(429);
    }
}
