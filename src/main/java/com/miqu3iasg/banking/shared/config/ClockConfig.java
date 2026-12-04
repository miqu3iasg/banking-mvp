package com.miqu3iasg.banking.shared.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures the {@link Clock} bean used for time-sensitive operations.
 *
 * <p>Provides a single {@link Clock#systemUTC()} instance so components that need "now" take it as
 * a dependency instead of calling {@code Instant.now()} directly. Currently only {@code
 * IdempotencyService} injects it; code that calls {@code Instant.now()} itself cannot be driven by
 * a replacement clock.
 */
@Configuration
public class ClockConfig {

    /**
     * Creates the shared system UTC clock.
     *
     * @return a {@link Clock} fixed to the UTC time zone
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
