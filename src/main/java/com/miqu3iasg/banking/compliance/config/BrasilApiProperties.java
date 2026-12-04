package com.miqu3iasg.banking.compliance.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for BrasilAPI integration, bound from {@code brasil-api.*}.
 *
 * <p>The compact constructor replaces missing or non-positive values with defaults, so a
 * misconfigured deployment still gets finite timeouts instead of none.
 *
 * @param baseUrl the API base URL; default {@code https://brasilapi.com.br/api}
 * @param connectTimeoutSeconds the TCP connect timeout in seconds; default 3 when non-positive
 * @param readTimeoutSeconds the socket read timeout in seconds; default 5 when non-positive
 */
@ConfigurationProperties(prefix = "brasil-api")
public record BrasilApiProperties(
        String baseUrl, int connectTimeoutSeconds, int readTimeoutSeconds) {

    /**
     * Applies defaults for missing values.
     *
     * <p>Only blank URLs and non-positive timeouts are replaced; any other value is used as given.
     */
    public BrasilApiProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "https://brasilapi.com.br/api";
        }

        if (connectTimeoutSeconds <= 0) {
            connectTimeoutSeconds = 3;
        }
        if (readTimeoutSeconds <= 0) {
            readTimeoutSeconds = 5;
        }
    }
}
