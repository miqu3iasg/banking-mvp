package com.miqu3iasg.banking.shared.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configures the Clock bean used for time-sensitive operations. */
@Configuration
public class ClockConfig {

    /**
     * Creates a system UTC clock.
     *
     * @return a Clock set to system UTC
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
