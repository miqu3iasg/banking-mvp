package com.miqu3iasg.banking.auth.security;

import com.miqu3iasg.banking.auth.domain.ApiKey;
import java.util.Collection;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

/** Class ApiKeyAuthenticationToken. */
public class ApiKeyAuthenticationToken extends AbstractAuthenticationToken {
    /** The Key. */
    private final ApiKey apiKey;

    public ApiKeyAuthenticationToken(
            ApiKey apiKeyValue, Collection<? extends GrantedAuthority> authorities) {
        super(authorities);
        this.apiKey = apiKeyValue;
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return null; // Raw key is not stored for security reasons
    }

    @Override
    public Object getPrincipal() {
        return this.apiKey;
    }

    public ApiKey getApiKey() {
        return apiKey;
    }
}
