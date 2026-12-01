package com.miqu3iasg.banking.auth.api.dto;

import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Class AuthResponse. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {

    /** The Access Token. */
    private String accessToken;

    /** The Refresh Token. */
    private String refreshToken;

    /** The Token Type. */
    private String tokenType;

    /** The Expires In. */
    private int expiresIn;

    /** The Roles. */
    private Set<String> roles;

    /** The Requires Mfa. */
    private boolean requiresMfa;
}
