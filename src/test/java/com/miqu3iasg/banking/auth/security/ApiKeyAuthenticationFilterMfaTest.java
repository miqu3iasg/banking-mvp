package com.miqu3iasg.banking.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.miqu3iasg.banking.auth.domain.AccountStatus;
import com.miqu3iasg.banking.auth.domain.ApiKey;
import com.miqu3iasg.banking.auth.domain.RoleEntity;
import com.miqu3iasg.banking.auth.domain.User;
import com.miqu3iasg.banking.auth.repository.UserRepository;
import com.miqu3iasg.banking.auth.service.ApiKeyService;
import com.miqu3iasg.banking.auth.service.MfaChallengeService;
import com.miqu3iasg.banking.shared.config.WebhookClientIpResolver;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Unit tests for {@link ApiKeyAuthenticationFilter} MFA enforcement (SEC-009).
 *
 * <p>Verifies that API key authentication enforces MFA for users with MFA-enabled roles.
 */
class ApiKeyAuthenticationFilterMfaTest {

    private ApiKeyAuthenticationFilter filter;

    @Mock private ApiKeyService apiKeyService;

    @Mock private WebhookClientIpResolver webhookClientIpResolver;

    @Mock private UserRepository userRepository;

    @Mock private MfaChallengeService mfaChallengeService;

    @Mock private HttpServletRequest request;

    private MockHttpServletResponse response;

    @Mock private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        filter =
                new ApiKeyAuthenticationFilter(
                        apiKeyService, webhookClientIpResolver, userRepository, mfaChallengeService);
        response = new MockHttpServletResponse();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("SEC-009: API key for MFA-enabled user without completed challenge returns 403")
    void mfaRequiredWithoutCompletedChallengeReturns403() throws Exception {
        // Given: request with API key header
        when(request.getHeader("X-API-Key")).thenReturn("bk_abcdef1234567890");
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn("127.0.0.1");

        // Given: API key validation succeeds
        UUID userId = UUID.randomUUID();
        ApiKey apiKey = new ApiKey();
        apiKey.setOwnerId(userId);
        apiKey.setKeyPrefix("bk_abcd1");
        apiKey.setScopes(new HashSet<>());
        when(apiKeyService.validateApiKey(anyString(), anyString()))
                .thenReturn(Optional.of(apiKey));

        // Given: user requires MFA but has no completed challenge
        RoleEntity mfaRole = new RoleEntity();
        mfaRole.setMfaRequired(true);
        User user = new User();
        user.setId(userId);
        user.setMfaEnabled(true);
        user.setRoles(Set.of(mfaRole));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(mfaChallengeService.hasCompletedChallenge(userId)).thenReturn(false);

        // When: filter processes the request
        filter.doFilterInternal(request, response, filterChain);

        // Then: 403 Forbidden
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    @DisplayName("SEC-009: API key for MFA-enabled user with completed challenge succeeds")
    void mfaRequiredWithCompletedChallengeSucceeds() throws Exception {
        // Given: request with API key header
        when(request.getHeader("X-API-Key")).thenReturn("bk_abcdef1234567890");
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn("127.0.0.1");

        // Given: API key validation succeeds
        UUID userId = UUID.randomUUID();
        ApiKey apiKey = new ApiKey();
        apiKey.setOwnerId(userId);
        apiKey.setKeyPrefix("bk_abcd1");
        apiKey.setScopes(new HashSet<>());
        when(apiKeyService.validateApiKey(anyString(), anyString()))
                .thenReturn(Optional.of(apiKey));

        // Given: user requires MFA and has completed challenge
        RoleEntity mfaRole = new RoleEntity();
        mfaRole.setMfaRequired(true);
        User user = new User();
        user.setId(userId);
        user.setMfaEnabled(true);
        user.setRoles(Set.of(mfaRole));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(mfaChallengeService.hasCompletedChallenge(userId)).thenReturn(true);

        // When: filter processes the request
        filter.doFilterInternal(request, response, filterChain);

        // Then: authentication was set in the security context
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().isAuthenticated())
                .isTrue();
    }

    @Test
    @DisplayName("SEC-009: API key for user without MFA succeeds")
    void userWithoutMfaSucceeds() throws Exception {
        // Given: request with API key header
        when(request.getHeader("X-API-Key")).thenReturn("bk_abcdef1234567890");
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn("127.0.0.1");

        // Given: API key validation succeeds
        UUID userId = UUID.randomUUID();
        ApiKey apiKey = new ApiKey();
        apiKey.setOwnerId(userId);
        apiKey.setKeyPrefix("bk_abcd1");
        apiKey.setScopes(new HashSet<>());
        when(apiKeyService.validateApiKey(anyString(), anyString()))
                .thenReturn(Optional.of(apiKey));

        // Given: user does not require MFA
        RoleEntity userRole = new RoleEntity();
        userRole.setMfaRequired(false);
        User user = new User();
        user.setId(userId);
        user.setMfaEnabled(false);
        user.setRoles(Set.of(userRole));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        // When: filter processes the request
        filter.doFilterInternal(request, response, filterChain);

        // Then: authentication was set in the security context
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().isAuthenticated())
                .isTrue();
    }
}
