package com.miqu3iasg.banking.auth.service;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * SMTP implementation of {@link EmailService}.
 *
 * <p>When {@code auth.email.enabled=false} (default in tests/dev), tokens are logged but not
 * delivered, and delivery is not marked as complete. When enabled, emails are sent via SMTP using
 * the configured host/port/credentials.
 */
@Slf4j
@Service
public class SmtpEmailService implements EmailService {

    /** The Auth Properties. */
    private final AuthProperties authProperties;

    /** The Smtp Host. */
    private final String smtpHost;

    /** The Smtp Port. */
    private final int smtpPort;

    /** The Smtp User. */
    private final String smtpUser;

    /** The Smtp Password. */
    private final String smtpPassword;

    /** The Enabled. */
    private final boolean enabled;

    public SmtpEmailService(
            AuthProperties authPropertiesValue,
            @Value("${auth.email.smtp.host:localhost}") String smtpHostValue,
            @Value("${auth.email.smtp.port:25}") int smtpPortValue,
            @Value("${auth.email.smtp.user:}") String smtpUserValue,
            @Value("${auth.email.smtp.password:}") String smtpPasswordValue,
            @Value("${auth.email.enabled:false}") boolean enabledValue) {
        this.authProperties = authPropertiesValue;
        this.smtpHost = smtpHostValue;
        this.smtpPort = smtpPortValue;
        this.smtpUser = smtpUserValue;
        this.smtpPassword = smtpPasswordValue;
        this.enabled = enabledValue;
    }

    @Override
    public boolean sendVerificationEmail(String to, String token, UUID userId) {
        if (!enabled) {
            log.warn(
                    "Email provider disabled. Verification token for user [{}] (email [{}]) would be sent: {}",
                    userId,
                    to,
                    token);
            return false;
        }
        return sendEmail(to, "Verify your email", buildVerificationEmailBody(token));
    }

    @Override
    public boolean sendPasswordResetEmail(String to, String token, UUID userId) {
        if (!enabled) {
            log.warn(
                    "Email provider disabled. Password reset token for user [{}] (email [{}]) would be sent: {}",
                    userId,
                    to,
                    token);
            return false;
        }
        return sendEmail(to, "Reset your password", buildPasswordResetEmailBody(token));
    }

    private boolean sendEmail(String to, String subject, String body) {
        try {
            sendSmtpEmail(to, subject, body);
            log.info("Email sent to {} with subject '{}'", to, subject);
            return true;
        } catch (Exception e) {
            log.error("Failed to send email to {}: {}", to, e.getMessage(), e);
            return false;
        }
    }

    private void sendSmtpEmail(String to, String subject, String body) throws Exception {
        // Minimal SMTP client using Java SE Socket. Suitable for development/testing;
        // production should use a dedicated email provider (SES/SendGrid/SMTP relay).
        try (var socket = new java.net.Socket(smtpHost, smtpPort);
                var out =
                        new java.io.BufferedWriter(
                                new java.io.OutputStreamWriter(socket.getOutputStream()));
                var in =
                        new java.io.BufferedReader(
                                new java.io.InputStreamReader(socket.getInputStream()))) {

            readResponse(in);
            sendCommand(out, in, "EHLO banking-mvp");
            if (!smtpUser.isEmpty()) {
                sendCommand(out, in, "AUTH LOGIN");
                sendCommand(
                        out, in, java.util.Base64.getEncoder().encodeToString(smtpUser.getBytes()));
                sendCommand(
                        out,
                        in,
                        java.util.Base64.getEncoder().encodeToString(smtpPassword.getBytes()));
            }
            sendCommand(out, in, "MAIL FROM:<" + smtpUser + ">");
            sendCommand(out, in, "RCPT TO:<" + to + ">");
            sendCommand(out, in, "DATA");
            out.write("Subject: " + subject + "\r\n");
            out.write("To: " + to + "\r\n");
            out.write("\r\n");
            out.write(body + "\r\n");
            out.write(".\r\n");
            out.flush();
            readResponse(in);
            sendCommand(out, in, "QUIT");
        }
    }

    private void sendCommand(java.io.BufferedWriter out, java.io.BufferedReader in, String command)
            throws Exception {
        out.write(command + "\r\n");
        out.flush();
        readResponse(in);
    }

    private void readResponse(java.io.BufferedReader in) throws Exception {
        String line;
        while ((line = in.readLine()) != null) {
            log.debug("SMTP response: {}", line);
            if (!line.startsWith("3") && line.length() >= 3 && Character.isDigit(line.charAt(3))) {
                break;
            }
        }
    }

    private String buildVerificationEmailBody(String token) {
        return """
            Verify your email address

            Use the following verification code: %s

            This code expires in 15 minutes.
            """
                .formatted(token);
    }

    private String buildPasswordResetEmailBody(String token) {
        return """
            Password reset requested

            Use the following reset code: %s

            This code expires in 15 minutes.
            If you did not request this, ignore this email.
            """
                .formatted(token);
    }
}
