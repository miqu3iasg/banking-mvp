package com.miqu3iasg.banking.auth.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Value;

/**
 * Request to verify a TOTP MFA code and complete the MFA challenge.
 *
 * <p>Used by {@code POST /api/v1/auth/mfa/verify} (SEC-002) to allow MFA-enabled users to complete
 * a TOTP challenge and obtain a short-lived challenge marker for accessing protected endpoints.
 */
@Value
@Builder
public class VerifyMfaRequest {

    /** The 6-digit TOTP code from the user's authenticator app. */
    @NotBlank(message = "TOTP code is required")
    @Size(min = 6, max = 6, message = "TOTP code must be 6 digits")
    @Pattern(regexp = "\\d{6}", message = "TOTP code must contain only digits")
    String code;
}
