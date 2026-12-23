package com.miqu3iasg.banking.auth.security;

import com.miqu3iasg.banking.auth.domain.ApiKey;
import java.util.Collection;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

/**
 * Authentication token for API key based authentication.
 *
 * <p>Principal is the {@link ApiKey} entity. Credentials are {@code null} (raw key never stored).
 * Authorities are derived from the API key's scopes, prefixed with {@code SCOPE_}.
 */
public class ApiKeyAuthenticationToken extends AbstractAuthenticationToken {
    /** The associated API key entity. */
    private final ApiKey apiKey;

    /**
     * Creates an API key authentication token.
     *
     * @param apiKeyValue the validated API key
     * @param authorities authorities derived from key scopes
     */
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

    /**
     * Returns the API key entity.
     *
     * @return the API key
     */
    public ApiKey getApiKey() {
        return apiKey;
    }
}
