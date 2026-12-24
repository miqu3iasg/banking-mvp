package com.miqu3iasg.banking.auth.security;

import com.miqu3iasg.banking.auth.domain.AccountStatus;
import java.util.Collection;
import java.util.UUID;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Spring Security {@link UserDetails} implementation for authenticated JWT/API key users.
 *
 * <p>Wraps user identity, roles (as authorities), and account status flags derived from the JWT
 * claims and current account status. Used by {@link JwtAuthenticationFilter} and {@link
 * ApiKeyAuthenticationFilter} to populate the security context.
 */
@Getter
public class AuthenticatedUser implements UserDetails {

    /** The user's UUID as string. */
    private final String userId;

    /** The user's email. */
    private final String email;

    /** Granted authorities (roles from JWT or scopes from API key). */
    private final Collection<? extends GrantedAuthority> authorities;

    /** Current account status. */
    private final AccountStatus status;

    /** {@code true} if account is not locked (status != LOCKED). */
    private final boolean accountNonLocked;

    /** {@code true} if account is active (status not SUSPENDED or DELETED). */
    private final boolean enabled;

    /** {@code true} if account is not deleted. */
    private final boolean accountNonExpired;

    /** Always {@code true} (password expiry not modeled separately). */
    private final boolean credentialsNonExpired;

    /**
     * Creates an authenticated user principal.
     *
     * @param userIdValue the user UUID string
     * @param emailValue the user email
     * @param authoritiesValue granted authorities
     * @param statusValue account status
     * @param accountNonLockedValue account non-locked flag
     * @param enabledValue enabled flag
     * @param accountNonExpiredValue account non-expired flag
     * @param credentialsNonExpiredValue credentials non-expired flag
     */
    public AuthenticatedUser(
            String userIdValue,
            String emailValue,
            Collection<? extends GrantedAuthority> authoritiesValue,
            AccountStatus statusValue,
            boolean accountNonLockedValue,
            boolean enabledValue,
            boolean accountNonExpiredValue,
            boolean credentialsNonExpiredValue) {
        this.userId = userIdValue;
        this.email = emailValue;
        this.authorities = authoritiesValue;
        this.status = statusValue;
        this.accountNonLocked = accountNonLockedValue;
        this.enabled = enabledValue;
        this.accountNonExpired = accountNonExpiredValue;
        this.credentialsNonExpired = credentialsNonExpiredValue;
    }

    /**
     * Returns the user ID as UUID.
     *
     * @return the user UUID
     */
    public UUID getUserIdAsUUID() {
        return UUID.fromString(userId);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return accountNonExpired;
    }

    @Override
    public boolean isAccountNonLocked() {
        return accountNonLocked;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return credentialsNonExpired;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
