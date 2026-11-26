package com.miqu3iasg.banking.auth.service;

import java.util.UUID;

/**
 * Service for sending account verification and password reset emails.
 *
 * <p>Tokens are generated and persisted by {@link UserService} / {@link PasswordService};
 * this service is responsible only for delivery. If no email provider is configured
 * ({@code auth.email.enabled=false}), tokens are logged but not delivered, and
 * delivery is not marked as complete.
 */
public interface EmailService {

    /**
     * Sends an email verification token to the user.
     *
     * @param to      recipient email address
     * @param token   verification token
     * @param userId  user UUID
     * @return {@code true} if the email was delivered (or provider disabled and logged)
     */
    boolean sendVerificationEmail(String to, String token, UUID userId);

    /**
     * Sends a password reset token to the user.
     *
     * @param to      recipient email address
     * @param token   reset token
     * @param userId  user UUID
     * @return {@code true} if the email was delivered (or provider disabled and logged)
     */
    boolean sendPasswordResetEmail(String to, String token, UUID userId);
}
