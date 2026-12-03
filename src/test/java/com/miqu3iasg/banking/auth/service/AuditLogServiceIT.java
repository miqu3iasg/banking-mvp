package com.miqu3iasg.banking.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.miqu3iasg.banking.auth.repository.AuditLogRepository;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Class AuditLogServiceIT. */
@SpringBootTest
@ActiveProfiles("auth-test")
@Testcontainers
class AuditLogServiceIT {

    /** The Container. */
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("banking_test")
                    .withUsername("test")
                    .withPassword("test")
                    .withReuse(true);

    /** The Audit Log Service. */
    @Autowired private AuditLogService auditLogService;

    /** The auditLogRepository. */
    @Autowired private AuditLogRepository auditLogRepository;

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("outbox.processor.enabled", () -> "false");
    }

    @Test
    void logLoginAttemptWhenSuccessThenLogsAudit() {
        UUID userId = UUID.randomUUID();

        String emailHash = "email_hash";

        String ipHash = "ip_hash";

        String userAgentHash = "ua_hash";

        auditLogService.logLoginAttempt(userId, emailHash, ipHash, userAgentHash, "SUCCESS", null);

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(
                        () -> {
                            var logs =
                                    auditLogRepository.findByUserId(userId, PageRequest.of(0, 10));
                            assertThat(logs.getContent()).hasSize(1);
                            assertThat(logs.getContent().get(0).getEventType()).isEqualTo("LOGIN");
                            assertThat(logs.getContent().get(0).getOutcome()).isEqualTo("SUCCESS");
                        });
    }

    @Test
    void logLoginAttemptWhenFailureThenLogsAudit() {
        UUID userId = UUID.randomUUID();

        String emailHash = "email_hash";

        String ipHash = "ip_hash";

        String userAgentHash = "ua_hash";

        String failureReason = "INVALID_PASSWORD";

        auditLogService.logLoginAttempt(
                userId, emailHash, ipHash, userAgentHash, "FAILURE", failureReason);

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(
                        () -> {
                            var logs =
                                    auditLogRepository.findByUserId(userId, PageRequest.of(0, 10));
                            assertThat(logs.getContent()).hasSize(1);
                            assertThat(logs.getContent().get(0).getEventType()).isEqualTo("LOGIN");
                            assertThat(logs.getContent().get(0).getOutcome()).isEqualTo("FAILURE");
                            assertThat(logs.getContent().get(0).getFailureReason())
                                    .isEqualTo(failureReason);
                        });
    }

    @Test
    void logRegistrationWhenValidThenLogsAudit() {
        UUID userId = UUID.randomUUID();

        String email = "test@example.com";

        String ipHash = "ip_hash";

        auditLogService.logRegistration(userId, email, ipHash, "SUCCESS");

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(
                        () -> {
                            var logs =
                                    auditLogRepository.findByUserId(userId, PageRequest.of(0, 10));
                            assertThat(logs.getContent()).hasSize(1);
                            assertThat(logs.getContent().get(0).getEventType())
                                    .isEqualTo("REGISTRATION");
                        });
    }

    @Test
    void logTokenRefreshWhenSuccessThenLogsAudit() {
        UUID userId = UUID.randomUUID();

        auditLogService.logTokenRefresh(userId, "SUCCESS", null);

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(
                        () -> {
                            var logs =
                                    auditLogRepository.findByUserId(userId, PageRequest.of(0, 10));
                            assertThat(logs.getContent()).hasSize(1);
                            assertThat(logs.getContent().get(0).getEventType())
                                    .isEqualTo("TOKEN_REFRESH");
                        });
    }

    @Test
    void logTokenRefreshWhenFailureThenLogsAudit() {
        UUID userId = UUID.randomUUID();

        auditLogService.logTokenRefresh(userId, "FAILURE", "TOKEN_EXPIRED");

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(
                        () -> {
                            var logs =
                                    auditLogRepository.findByUserId(userId, PageRequest.of(0, 10));
                            assertThat(logs.getContent()).hasSize(1);
                            assertThat(logs.getContent().get(0).getEventType())
                                    .isEqualTo("TOKEN_REFRESH");
                            assertThat(logs.getContent().get(0).getOutcome()).isEqualTo("FAILURE");
                        });
    }

    @Test
    void logPasswordChangeWhenValidThenLogsAudit() {
        UUID userId = UUID.randomUUID();

        auditLogService.logPasswordChange(userId, "ip_hash", "SUCCESS");

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(
                        () -> {
                            var logs =
                                    auditLogRepository.findByUserId(userId, PageRequest.of(0, 10));
                            assertThat(logs.getContent()).hasSize(1);
                            assertThat(logs.getContent().get(0).getEventType())
                                    .isEqualTo("PASSWORD_CHANGE");
                        });
    }

    @Test
    void logMfaAttemptWhenValidThenLogsAudit() {
        UUID userId = UUID.randomUUID();

        String ipHash = "ip_hash";

        auditLogService.logMfaAttempt(userId, ipHash, "SUCCESS", null);

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(
                        () -> {
                            var logs =
                                    auditLogRepository.findByUserId(userId, PageRequest.of(0, 10));
                            assertThat(logs.getContent()).hasSize(1);
                            assertThat(logs.getContent().get(0).getEventType())
                                    .isEqualTo("MFA_ATTEMPT");
                        });
    }

    @Test
    void logAdminActionWhenValidThenLogsAudit() {
        UUID userId = UUID.randomUUID();

        String adminId = "admin_" + UUID.randomUUID();

        auditLogService.logAdminAction(
                userId, "API_KEY_CREATED", "ADMIN_ACTION", adminId, "SUCCESS");

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(
                        () -> {
                            var logs =
                                    auditLogRepository.findByUserId(userId, PageRequest.of(0, 10));
                            assertThat(logs.getContent()).hasSize(1);
                            assertThat(logs.getContent().get(0).getEventType())
                                    .isEqualTo("API_KEY_CREATED");
                        });
    }
}
