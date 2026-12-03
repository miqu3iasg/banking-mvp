package com.miqu3iasg.banking.boleto.gateway.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * OAuth2 token response from Efí Bank.
 *
 * @param accessToken the OAuth2 access token
 * @param tokenType the token type (e.g., "Bearer")
 * @param expiresIn the expiration time in seconds
 * @param scope the token scope
 */
public record EfiTokenResponse(
        @JsonProperty("access_token") String accessToken,
        @JsonProperty("token_type") String tokenType,
        @JsonProperty("expires_in") int expiresIn,
        String scope) {}
