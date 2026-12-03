package com.miqu3iasg.banking.auth.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Class PasswordResetRequest. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PasswordResetRequest {
    /** The Email. */
    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    private String email;
}
