package com.miqu3iasg.banking.auth.security;

import com.miqu3iasg.banking.auth.domain.AccountStatus;
import java.util.Collection;
import java.util.UUID;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** Class AuthenticatedUser. */
@Getter
public class AuthenticatedUser implements UserDetails {

    /** The User. */
    private final String userId;

    /** The Email. */
    private final String email;

    /** The authorities. */
    private final Collection<? extends GrantedAuthority> authorities;

    /** The Status. */
    private final AccountStatus status;

    /** The Account Non Locked. */
    private final boolean accountNonLocked;

    /** The Enabled. */
    private final boolean enabled;

    /** The Account Non Expired. */
    private final boolean accountNonExpired;

    /** The Credentials Non Expired. */
    private final boolean credentialsNonExpired;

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
