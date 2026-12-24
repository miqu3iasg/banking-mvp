package com.miqu3iasg.banking.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.miqu3iasg.banking.auth.domain.ApiKey;
import com.miqu3iasg.banking.auth.repository.UserRepository;
import com.miqu3iasg.banking.auth.service.ApiKeyService;
import com.miqu3iasg.banking.auth.service.MfaChallengeService;
import com.miqu3iasg.banking.shared.config.WebhookClientIpResolver;
import java.util.Optional;
import java.util.Set;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Unit tests for {@link ApiKeyAuthenticationFilter} trusted proxy behavior (SEC-006).
 *
 * <p>Verifies that the filter uses {@link WebhookClientIpResolver} to resolve the client IP
 * instead of {@code request.getRemoteAddr()} directly, so IP allowlist checks on API keys work
 * correctly behind reverse proxies.
 */
class ApiKeyAuthenticationFilterTrustedProxyTest {

    private ApiKeyAuthenticationFilter filter;

    @Mock private ApiKeyService apiKeyService;

    @Mock private WebhookClientIpResolver webhookClientIpResolver;

    @Mock private UserRepository userRepository;

    @Mock private MfaChallengeService mfaChallengeService;

    @Mock private HttpServletRequest request;

    @Mock private HttpServletResponse response;

    @Mock private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        filter =
                new ApiKeyAuthenticationFilter(
                        apiKeyService,
                        webhookClientIpResolver,
                        userRepository,
                        mfaChallengeService);
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("SEC-006: Uses WebhookClientIpResolver instead of request.getRemoteAddr")
    void usesTrustedProxyResolverForClientIp() throws Exception {
        // Given: request with API key header
        String apiKey = "bk_abcdef1234567890";
        when(request.getHeader("X-API-Key")).thenReturn(apiKey);

        // Given: WebhookClientIpResolver returns a specific IP (from X-Forwarded-For via trusted proxy)
        String resolvedIp = "203.0.113.5";
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(resolvedIp);

        // Given: remoteAddr is different (the proxy IP)
        when(request.getRemoteAddr()).thenReturn("10.0.0.1");

        // Given: API key validation succeeds with the resolved IP
        ApiKey apiKeyEntity = createMockApiKey();
        when(apiKeyService.validateApiKey(apiKey, resolvedIp))
                .thenReturn(Optional.of(apiKeyEntity));

        // When: filter processes the request
        filter.doFilterInternal(request, response, filterChain);

        // Then: validateApiKey was called with the resolved IP (not remoteAddr)
        verify(apiKeyService).validateApiKey(apiKey, resolvedIp);

        // Then: authentication was set in the security context
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().isAuthenticated())
                .isTrue();
    }

    @Test
    @DisplayName("SEC-006: Invalid API key with trusted proxy IP is rejected")
    void invalidApiKeyRejectedWithResolvedIp() throws Exception {
        // Given: request with API key header
        String apiKey = "bk_abcdef1234567890";
        when(request.getHeader("X-API-Key")).thenReturn(apiKey);

        // Given: WebhookClientIpResolver returns a specific IP
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn("203.0.113.5");

        // Given: remoteAddr is different
        when(request.getRemoteAddr()).thenReturn("10.0.0.1");

        // Given: API key validation throws an exception
        when(apiKeyService.validateApiKey(anyString(), anyString()))
                .thenThrow(
                        new org.springframework.security.authentication.AuthenticationServiceException(
                                "Invalid API key"));

        // When: filter processes the request
        // Then: exception is thrown
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> filter.doFilterInternal(request, response, filterChain))
                .isInstanceOf(
                        org.springframework.security.authentication.AuthenticationServiceException.class);
    }

    private ApiKey createMockApiKey() {
        ApiKey key = new ApiKey();
        key.setKeyPrefix("bk_abcd1");
        key.setScopes(Set.of());
        return key;
    }
}
