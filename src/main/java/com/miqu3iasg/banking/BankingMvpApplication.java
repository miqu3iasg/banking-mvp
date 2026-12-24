package com.miqu3iasg.banking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Application entry point and root Spring Boot configuration.
 *
 * <p>Enables JPA auditing ({@code @EnableJpaAuditing}), the Caffeine/Spring cache abstraction, and
 * Spring's {@code @Scheduled} processing. Auditing fills {@code createdAt}/{@code updatedAt} on
 * {@code AuditableEntity} subclasses; no {@code AuditorAware} bean exists, so the {@code *By}
 * columns are not populated automatically.
 */
@SpringBootApplication
@EnableJpaAuditing
@EnableCaching
@EnableScheduling
public class BankingMvpApplication {

    /**
     * Starts the Spring Boot application.
     *
     * @param args command-line arguments passed to Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(BankingMvpApplication.class, args);
    }
}
