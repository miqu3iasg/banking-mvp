package com.miqu3iasg.banking.auth.api.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Class PasswordResetConfirmRequest. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PasswordResetConfirmRequest {
    /** The Token. */
    @NotBlank(message = "Token is required")
    private String token;

    /** The New Password. */
    @NotBlank(message = "New password is required")
    private String newPassword;
}
