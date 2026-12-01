package com.miqu3iasg.banking.auth.security;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import com.miqu3iasg.banking.auth.domain.AccountStatus;
import com.miqu3iasg.banking.auth.domain.RoleEntity;
import com.miqu3iasg.banking.auth.domain.User;
import com.miqu3iasg.banking.auth.repository.UserRepository;
import com.miqu3iasg.banking.auth.service.MfaChallengeService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/** Class JwtAuthenticationFilter. */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** The Jwt Service. */
    private final JwtService jwtService;

    /** The Auth Properties. */
    private final AuthProperties authProperties;

    /** The User Repository. */
    private final UserRepository userRepository;

    /** The Mfa Challenge Service. */
    private final MfaChallengeService mfaChallengeService;

    /** The Path Matcher. */
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String jwt = extractJwtFromRequest(request);

            if (StringUtils.hasText(jwt) && jwtService.validateToken(jwt)) {
                String email = jwtService.getEmailFromToken(jwt);
                Set<String> roles = jwtService.getRolesFromToken(jwt);
                AccountStatus status = jwtService.getStatusFromToken(jwt);

                String userId = jwtService.getUserIdFromToken(jwt).toString();

                UUID userUuid = UUID.fromString(userId);

                // Enforce MFA: users with requiresMfa=true must complete a TOTP challenge
                // before accessing protected endpoints.
                boolean requiresMfa = false;

                var userOpt = userRepository.findByIdWithRoles(userUuid);
                if (userOpt.isPresent()) {
                    User user = userOpt.get();
                    if (user.isMfaEnabled()) {
                        for (RoleEntity role : user.getRoles()) {
                            if (role.isMfaRequired()) {
                                requiresMfa = true;
                                break;
                            }
                        }
                    }
                }

                if (requiresMfa && !mfaChallengeService.hasCompletedChallenge(userUuid)) {
                    log.warn("MFA challenge not completed for user: {}", userId);
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    return;
                }

                // Single-use MFA challenge: clear after successful validation
                if (requiresMfa) {
                    mfaChallengeService.clearChallenge(userUuid);
                }

                List<SimpleGrantedAuthority> authorities =
                        roles.stream()
                                .map(SimpleGrantedAuthority::new)
                                .collect(Collectors.toList());

                boolean accountNonLocked = status != AccountStatus.LOCKED;
                boolean enabled =
                        status != AccountStatus.SUSPENDED && status != AccountStatus.DELETED;
                boolean accountNonExpired = status != AccountStatus.DELETED;

                boolean credentialsNonExpired = true;

                AuthenticatedUser authenticatedUser =
                        new AuthenticatedUser(
                                userId,
                                email,
                                authorities,
                                status,
                                accountNonLocked,
                                enabled,
                                accountNonExpired,
                                credentialsNonExpired);

                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                authenticatedUser, null, authorities);
                authentication.setDetails(
                        new WebAuthenticationDetailsSource().buildDetails(request));

                SecurityContextHolder.getContext().setAuthentication(authentication);

                request.setAttribute("userId", userId);
                request.setAttribute("email", email);
            }
        } catch (Exception ex) {
            log.warn("JWT authentication failed: {}", ex.getMessage());
            log.debug("Full authentication failure details", ex);
        }

        filterChain.doFilter(request, response);
    }

    private String extractJwtFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        List<String> publicPaths = authProperties.getSecurity().getPublicPaths();
        return publicPaths.stream().anyMatch(pattern -> pathMatcher.match(pattern, path));
    }
}
