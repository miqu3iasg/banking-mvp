package com.miqu3iasg.banking.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for retry behaviour, bound from {@code banking.retry.*}.
 *
 * <p>Values are read by {@link RetryConfig} when building the retry templates. Non-positive inputs
 * are replaced with defaults by the compact constructor, so a missing or invalid property never
 * disables retries silently.
 *
 * @param maxAttempts total attempts including the first try; default 3 when non-positive
 * @param baseDelayMs initial backoff interval in milliseconds; default 50 when non-positive
 * @param multiplier growth factor applied to the interval after each retry; default 2.0 when
 *     non-positive
 * @param maxDelayMs upper bound for a single backoff interval; default {@code baseDelayMs * 10}
 *     when non-positive
 */
@ConfigurationProperties(prefix = "banking.retry")
public record RetryProperties(

        /** Maximum number of attempts (initial try + retries). Default: 3 */
        int maxAttempts,

        /** Base delay in milliseconds before the first retry. Default: 50ms */
        long baseDelayMs,

        /**
         * Exponential multiplier applied to the base delay on each subsequent retry. Default: 2.0 →
         * delays ~50ms, ~100ms, ~200ms
         */
        double multiplier,

        /** Maximum delay cap in milliseconds. Default: 500ms (baseDelayMs * 10) */
        long maxDelayMs) {

    /**
     * Replaces non-positive values with defaults.
     *
     * <p>{@code maxDelayMs} is derived from the already-defaulted {@code baseDelayMs}, so a custom
     * base delay also moves the cap unless the cap is set explicitly.
     */
    public RetryProperties {
        if (maxAttempts <= 0) {
            maxAttempts = 3;
        }
        if (baseDelayMs <= 0) {
            baseDelayMs = 50L;
        }
        if (multiplier <= 0) {
            multiplier = 2.0;
        }
        if (maxDelayMs <= 0) {
            maxDelayMs = baseDelayMs * 10;
        }
    }
}
