package com.miqu3iasg.banking.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.miqu3iasg.banking.auth.domain.ApiKey;
import com.miqu3iasg.banking.auth.domain.RoleEntity;
import com.miqu3iasg.banking.auth.domain.User;
import com.miqu3iasg.banking.auth.repository.UserRepository;
import com.miqu3iasg.banking.auth.service.ApiKeyService;
import com.miqu3iasg.banking.auth.service.MfaChallengeService;
import com.miqu3iasg.banking.shared.config.WebhookClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/** Class ApiKeyAuthenticationFilterTest. */
@ExtendWith(MockitoExtension.class)
class ApiKeyAuthenticationFilterTest {

    /** The Key Service. */
    @Mock private ApiKeyService apiKeyService;

    /** The Webhook Client Ip Resolver. */
    @Mock private WebhookClientIpResolver webhookClientIpResolver;

    /** The User Repository. */
    @Mock private UserRepository userRepository;

    /** The MFA Challenge Service. */
    @Mock private MfaChallengeService mfaChallengeService;

    /** The request. */
    @Mock private HttpServletRequest request;

    /** The response. */
    @Mock private HttpServletResponse response;

    /** The filterChain. */
    @Mock private jakarta.servlet.FilterChain filterChain;

    /** The filter. */
    @InjectMocks private ApiKeyAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void authenticateWithValidKeyPopulatesSecurityContext() throws Exception {
        // Arrange
        String rawKey = "bk_valid_key_123";

        String clientIp = "127.0.0.1";

        ApiKey apiKey = ApiKey.builder().keyPrefix("bk_valid").name("Test Key").build();

        when(request.getHeader("X-API-Key")).thenReturn(rawKey);
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(clientIp);
        when(apiKeyService.validateApiKey(rawKey, clientIp))
                .thenReturn(Optional.of(apiKey));

        // Act
        filter.doFilterInternal(request, response, filterChain);

        // Assert
        SecurityContext context = SecurityContextHolder.getContext();
        assertThat(context.getAuthentication()).isNotNull();
        assertThat(context.getAuthentication()).isInstanceOf(ApiKeyAuthenticationToken.class);
        assertThat(((ApiKeyAuthenticationToken) context.getAuthentication()).getApiKey())
                .isEqualTo(apiKey);
    }

    @Test
    void authenticateWithInvalidKeyLeavesContextEmpty() throws Exception {
        // Arrange
        String rawKey = "bk_invalid_key";

        String clientIp = "127.0.0.1";
        when(request.getHeader("X-API-Key")).thenReturn(rawKey);
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(clientIp);
        when(apiKeyService.validateApiKey(rawKey, clientIp)).thenReturn(Optional.empty());

        // Act
        filter.doFilterInternal(request, response, filterChain);

        // Assert
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void authenticateWithExpiredOrRevokedKeyThrowsException() throws Exception {
        // Arrange
        String rawKey = "bk_expired_key";

        String clientIp = "127.0.0.1";
        when(request.getHeader("X-API-Key")).thenReturn(rawKey);
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(clientIp);
        when(apiKeyService.validateApiKey(rawKey, clientIp))
                .thenThrow(
                        new com.miqu3iasg.banking.auth.exception.ApiKeyException(
                                com.miqu3iasg.banking.auth.exception.AuthFaultCode.API_002));

        // Act & Assert
        org.junit.jupiter.api.Assertions.assertThrows(
                com.miqu3iasg.banking.auth.exception.ApiKeyException.class,
                () -> filter.doFilterInternal(request, response, filterChain));
    }

    @Test
    void authenticateWithIpMismatchThrowsException() throws Exception {
        // Arrange
        String rawKey = "bk_valid_key";

        String clientIp = "192.168.1.1";
        when(request.getHeader("X-API-Key")).thenReturn(rawKey);
        when(webhookClientIpResolver.resolveClientIp(request)).thenReturn(clientIp);
        when(apiKeyService.validateApiKey(rawKey, clientIp))
                .thenThrow(
                        new com.miqu3iasg.banking.auth.exception.ApiKeyException(
                                com.miqu3iasg.banking.auth.exception.AuthFaultCode.API_004));

        // Act & Assert
        org.junit.jupiter.api.Assertions.assertThrows(
                com.miqu3iasg.banking.auth.exception.ApiKeyException.class,
                () -> filter.doFilterInternal(request, response, filterChain));
    }

    @Test
    void authenticateWithoutKeyHeaderLeavesContextEmpty() throws Exception {
        // Arrange
        when(request.getHeader("X-API-Key")).thenReturn(null);

        // Act
        filter.doFilterInternal(request, response, filterChain);

        // Assert
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }
}
