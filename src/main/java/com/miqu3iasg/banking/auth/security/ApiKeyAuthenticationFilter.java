package com.miqu3iasg.banking.auth.security;

import com.miqu3iasg.banking.auth.domain.ApiKey;
import com.miqu3iasg.banking.auth.domain.RoleEntity;
import com.miqu3iasg.banking.auth.domain.User;
import com.miqu3iasg.banking.auth.repository.UserRepository;
import com.miqu3iasg.banking.auth.service.ApiKeyService;
import com.miqu3iasg.banking.auth.service.MfaChallengeService;
import com.miqu3iasg.banking.shared.config.WebhookClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Spring Security filter that authenticates requests via API Key (X-API-Key header).
 *
 * <p>Flow:
 *
 * <ol>
 *   <li>Extracts API key from {@code X-API-Key} header
 *   <li>Validates via {@link ApiKeyService#validateApiKey} (hash match, prefix check, expiry, IP
 *       allowlist, scopes)
 *   <li>Enforces MFA: users with MFA-enabled roles must have completed a TOTP challenge (checked
 *       via {@link MfaChallengeService})
 *   <li>Creates {@link ApiKeyAuthenticationToken} with scopes as {@code SCOPE_*} authorities
 *   <li>Sets authentication in {@code SecurityContextHolder}
 * </ol>
 *
 * <p>If no API key header is present, the filter chain continues (allows JWT auth to proceed).
 * Validation failures are thrown to be handled by {@link SecurityErrorHandler}.
 *
 * <p>Client IP resolution respects trusted proxies via {@code WebhookClientIpResolver}, so IP
 * allowlist checks on API keys work correctly behind reverse proxies.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    /** Header name for API key authentication. */
    private static final String API_KEY_HEADER = "X-API-Key";

    /** Service for API key validation and lookup. */
    private final ApiKeyService apiKeyService;

    /** Resolves the client IP, honoring trusted proxies via {@code X-Forwarded-For}. */
    private final WebhookClientIpResolver webhookClientIpResolver;

    /** User lookup for MFA requirement check. */
    private final UserRepository userRepository;

    /** MFA challenge completion tracker. */
    private final MfaChallengeService mfaChallengeService;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String rawKey = request.getHeader(API_KEY_HEADER);
        if (rawKey == null || rawKey.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = webhookClientIpResolver.resolveClientIp(request);

        try {
            Optional<ApiKey> apiKeyOptional = apiKeyService.validateApiKey(rawKey, clientIp);

            if (apiKeyOptional.isPresent()) {
                ApiKey apiKey = apiKeyOptional.get();

                // Enforce MFA: users with requiresMfa=true must complete a TOTP challenge
                Optional<User> userOpt = userRepository.findById(apiKey.getOwnerId());
                if (userOpt.isPresent()) {
                    User user = userOpt.get();
                    if (user.isMfaEnabled()) {
                        for (RoleEntity role : user.getRoles()) {
                            if (role.isMfaRequired()) {
                                if (!mfaChallengeService.hasCompletedChallenge(user.getId())) {
                                    log.warn(
                                            "MFA challenge not completed for API key user: {}",
                                            user.getId());
                                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                                    return;
                                }
                                break;
                            }
                        }
                    }
                }

                var authorities =
                        apiKey.getScopes().stream()
                                .map(
                                        permission ->
                                                new SimpleGrantedAuthority(
                                                        "SCOPE_" + permission.name()))
                                .collect(Collectors.toList());

                ApiKeyAuthenticationToken auth = new ApiKeyAuthenticationToken(apiKey, authorities);
                SecurityContextHolder.getContext().setAuthentication(auth);

                log.debug("Authenticated request with API key: {}", apiKey.getKeyPrefix());
            }
        } catch (Exception e) {
            log.warn("API key authentication failed: {}", e.getMessage());
            // Let SecurityErrorHandler handle the exception via the filter chain
            throw e;
        }

        filterChain.doFilter(request, response);
    }
}
