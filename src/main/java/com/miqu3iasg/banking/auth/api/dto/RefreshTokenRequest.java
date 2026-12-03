package com.miqu3iasg.banking.auth.api.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Class RefreshTokenRequest. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefreshTokenRequest {
    /** The Refresh Token. */
    @NotBlank(message = "Refresh token is required")
    private String refreshToken;
}
