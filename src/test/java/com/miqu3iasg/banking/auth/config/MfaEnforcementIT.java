package com.miqu3iasg.banking.auth.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.miqu3iasg.banking.auth.domain.AccountStatus;
import com.miqu3iasg.banking.auth.domain.Permission;
import com.miqu3iasg.banking.auth.domain.Role;
import com.miqu3iasg.banking.auth.domain.RoleEntity;
import com.miqu3iasg.banking.auth.domain.User;
import com.miqu3iasg.banking.auth.repository.RoleRepository;
import com.miqu3iasg.banking.auth.repository.UserRepository;
import com.miqu3iasg.banking.auth.security.JwtService;
import com.miqu3iasg.banking.auth.service.MfaChallengeService;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Class MfaEnforcementIT. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("auth-test")
@Testcontainers
class MfaEnforcementIT {

    /** The Container. */
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("banking_mfa_test")
                    .withUsername("test")
                    .withPassword("test");

    /** The Container. */
    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    /** The Port. */
    @LocalServerPort private int port;

    /** The userRepository. */
    @Autowired private UserRepository userRepository;

    /** The roleRepository. */
    @Autowired private RoleRepository roleRepository;

    /** The jwtService. */
    @Autowired private JwtService jwtService;

    /** The mfaChallengeService. */
    @Autowired private MfaChallengeService mfaChallengeService;

    /** The jdbcTemplate. */
    @Autowired private JdbcTemplate jdbcTemplate;

    /** The Web Test Client. */
    private WebTestClient webTestClient;

    /** The Mfa User. */
    private User mfaUser;

    /** The Mfa Jwt. */
    private String mfaJwt;

    /** The Mfa User. */
    private UUID mfaUserId;

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("outbox.processor.enabled", () -> "false");
    }

    @BeforeEach
    void setUp() {
        // Clean all tables to ensure test isolation
        jdbcTemplate.execute("DELETE FROM user_roles");
        jdbcTemplate.execute("DELETE FROM role_permissions");
        jdbcTemplate.execute("DELETE FROM roles");
        jdbcTemplate.execute("DELETE FROM users");
        jdbcTemplate.execute("DELETE FROM transactions");
        jdbcTemplate.execute("DELETE FROM accounts");
        jdbcTemplate.execute("DELETE FROM outbox_events");
        jdbcTemplate.execute("DELETE FROM idempotency_keys");
        jdbcTemplate.execute("DELETE FROM refresh_tokens");
        jdbcTemplate.execute("DELETE FROM api_keys");
        jdbcTemplate.execute("DELETE FROM audit_log");
        jdbcTemplate.execute("DELETE FROM mfa_backup_codes");
        jdbcTemplate.execute("DELETE FROM password_reset_tokens");
        jdbcTemplate.execute("DELETE FROM email_verification_tokens");
        jdbcTemplate.execute("DELETE FROM password_history");
        jdbcTemplate.execute("DELETE FROM login_attempts");

        // Clear Redis challenge markers from previous tests
        mfaChallengeService.clearChallenge(mfaUserId != null ? mfaUserId : UUID.randomUUID());

        webTestClient = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();

        RoleEntity mfaRole =
                roleRepository.save(
                        RoleEntity.builder()
                                .name(Role.ROLE_USER)
                                .description("MFA required role")
                                .permissions(EnumSet.of(Permission.ACCOUNT_READ))
                                .mfaRequired(true)
                                .build());

        mfaUser =
                userRepository.save(
                        User.builder()
                                .email("mfa-user@example.com")
                                .emailHash("hash")
                                .status(AccountStatus.ACTIVE)
                                .emailVerified(true)
                                .mfaEnabled(true)
                                .roles(new HashSet<>(Set.of(mfaRole)))
                                .failedLoginAttempts(0)
                                .lastLoginAt(Instant.now())
                                .passwordChangedAt(Instant.now())
                                .passwordExpiresAt(Instant.now().plus(Duration.ofDays(90)))
                                .forcePasswordReset(false)
                                .consentEmail(true)
                                .consentTimestamp(Instant.now())
                                .createdAt(Instant.now())
                                .updatedAt(Instant.now())
                                .build());

        mfaUserId = mfaUser.getId();

        mfaJwt =
                jwtService.generateAccessToken(
                        mfaUserId,
                        mfaUser.getEmail(),
                        Set.of("USER"),
                        Map.of(),
                        AccountStatus.ACTIVE);
    }

    @DisplayName("MFA enforcement")
    @Nested
    class MfaEnforcement {

        @Test
        void protectedEndpointRejectsMfaUserWithoutCompletedChallenge() {
            webTestClient
                    .get()
                    .uri("/accounts/{id}", mfaUserId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + mfaJwt)
                    .exchange()
                    .expectStatus()
                    .isForbidden();
        }

        @DisplayName("When MFA challenge is completed")
        @Nested
        class WithCompletedChallenge {

            @BeforeEach
            void completeChallenge() {
                mfaChallengeService.recordCompletedChallenge(mfaUserId);
            }

            @Test
            void protectedEndpointAcceptsMfaUserWithCompletedChallenge() {
                var response =
                        webTestClient
                                .get()
                                .uri("/accounts/{id}", mfaUserId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + mfaJwt)
                                .exchange()
                                .returnResult(Void.class);

                int status = response.getStatus().value();
                assertThat(status).isIn(200, 404);
            }
        }
    }
}
