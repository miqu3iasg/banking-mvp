package com.miqu3iasg.banking.pix.config;

import com.miqu3iasg.banking.shared.config.EfiProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for Efí PIX integration.
 *
 * <p>All fields are bound from the {@code efi.pix.*} configuration prefix.
 *
 * @param clientId the clientId.
 * @param clientSecret the clientSecret.
 * @param certificatePath the certificatePath.
 * @param certificatePassword the certificatePassword.
 * @param webhookUrl the webhookUrl.
 * @param sandbox the sandbox.
 * @param chargeExpiresInSeconds the chargeExpiresInSeconds.
 * @param responseTimeoutInSeconds the responseTimeoutInSeconds.
 * @param baseUrlOverride the baseUrlOverride.
 */
@Validated
@ConfigurationProperties(prefix = "efi.pix")
public record EfiPixProperties(
        @NotBlank String clientId,
        @NotBlank String clientSecret,

        /**
         * Filesystem path to the PKCS#12 (.p12) certificate downloaded from Efí Bank dashboard.
         * Mandatory on every request to the Efí PIX API, including the OAuth2 token request.
         */
        @NotBlank String certificatePath,

        /**
         * Password for the PKCS#12 certificate. Efí Bank generates sandbox certificates with empty
         * password by default.
         */
        String certificatePassword,

        /**
         * Public HTTPS URL of our webhook endpoint, registered with Efí Bank per PIX key. Must end
         * with "?ignorar=" to handle the "/pix" suffix that Efí Bank appends to the URL on actual
         * payment notifications.
         */
        @NotBlank String webhookUrl,

        /**
         * {@code true} → Sandbox, {@code false} → Production. Defaults to {@code true} so a
         * misconfigured deployment hits sandbox instead of billing real accounts.
         */
        @NotNull Boolean sandbox,

        /** QR Code validity window in seconds. Default: 3600 (1 hour). */
        @Positive int chargeExpiresInSeconds,

        /** WebClient response timeout in seconds. Default: 30. */
        @Positive int responseTimeoutInSeconds,

        /**
         * Optional override for the Efí Bank API base URL. When set, takes precedence over the
         * sandbox-computed URL. Intended exclusively for integration tests that redirect traffic to
         * a WireMock server. Must not be set in production or staging environments.
         */
        String baseUrlOverride)
        implements EfiProperties {

    /**
     * Resolves the correct base URL based on the sandbox flag.
     *
     * @return the Efí Bank API base URL
     */
    @Override
    public String baseUrl() {
        if (baseUrlOverride != null && !baseUrlOverride.isBlank()) {
            return baseUrlOverride;
        }

        return Boolean.TRUE.equals(sandbox)
                ? "https://pix-h.api.efipay.com.br"
                : "https://pix.api.efipay.com.br";
    }
}
