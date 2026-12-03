package com.miqu3iasg.banking.auth.api.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Class PasswordChangeRequest. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PasswordChangeRequest {
    /** The Current Password. */
    @NotBlank(message = "Current password is required")
    private String currentPassword;

    /** The New Password. */
    @NotBlank(message = "New password is required")
    private String newPassword;
}
