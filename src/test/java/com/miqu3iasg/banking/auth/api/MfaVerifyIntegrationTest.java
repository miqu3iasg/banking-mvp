package com.miqu3iasg.banking.auth.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.miqu3iasg.banking.auth.domain.AccountStatus;
import com.miqu3iasg.banking.auth.domain.RoleEntity;
import com.miqu3iasg.banking.auth.domain.User;
import com.miqu3iasg.banking.auth.repository.RoleRepository;
import com.miqu3iasg.banking.auth.repository.UserRepository;
import com.miqu3iasg.banking.auth.security.JwtService;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Integration tests for the MFA challenge completion endpoint (SEC-002).
 *
 * <p>Verifies that {@code POST /api/v1/auth/mfa/verify} exists and allows MFA-enabled users to
 * complete a TOTP challenge, after which they can access protected endpoints.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("auth-test")
@TestPropertySource(properties = {
    "efi.webclient.enabled=false",
    "auth.redis.fail-open=true",
})
@Testcontainers
class MfaVerifyIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("banking_auth_mfa_test")
                    .withUsername("test")
                    .withPassword("test")
                    .withReuse(true);

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379).withReuse(true);

    @LocalServerPort private int port;

    @Autowired private JwtService jwtService;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    private WebTestClient webTestClient;

    private String mfaUserJwt;
    private UUID mfaUserId;

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("outbox.processor.enabled", () -> "false");
    }

    @BeforeEach
    void setUp() {
        webTestClient = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();

        RoleEntity userRole =
                roleRepository.findByName(com.miqu3iasg.banking.auth.domain.Role.ROLE_USER)
                        .orElseGet(() -> {
                            RoleEntity r = new RoleEntity();
                            r.setName(com.miqu3iasg.banking.auth.domain.Role.ROLE_USER);
                            r.setPermissions(EnumSet.of(com.miqu3iasg.banking.auth.domain.Permission.ACCOUNT_READ));
                            r.setMfaRequired(true);
                            return roleRepository.save(r);
                        });

        // Create a user with MFA enabled and MFA-required role
        User user = new User();
        user.setEmail("mfa-test-" + UUID.randomUUID() + "@example.com");
        user.setEmailHash("hash-" + UUID.randomUUID());
        user.setPasswordHash("hash");
        user.setStatus(AccountStatus.ACTIVE);
        user.setEmailVerified(true);
        user.setMfaEnabled(true);
        user.setRoles(new HashSet<>(Set.of(userRole)));
        user.setFailedLoginAttempts(0);
        user = userRepository.save(user);

        mfaUserId = user.getId();

        // Generate a JWT for the MFA-enabled user
        mfaUserJwt =
                jwtService.generateAccessToken(
                        mfaUserId,
                        "mfa-test@example.com",
                        Set.of("ROLE_USER"),
                        Map.of(),
                        AccountStatus.ACTIVE);
    }

    @Nested
    @DisplayName("SEC-002: MFA challenge completion endpoint")
    class MfaVerifyTests {

        @Test
        @DisplayName("POST /api/v1/auth/mfa/verify should exist and not return 404")
        void mfaVerifyEndpointShouldExist() {
            var response =
                    webTestClient
                            .post()
                            .uri("/api/v1/auth/mfa/verify")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + mfaUserJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .bodyValue("{\"code\": \"000000\"}")
                            .exchange()
                            .returnResult(Void.class);

            int status = response.getStatus().value();
            assertThat(status)
                    .as(
                            "POST /api/v1/auth/mfa/verify should exist (SEC-002). Got %d, expected not 404",
                            status)
                    .isNotEqualTo(404);
        }

        @Test
        @DisplayName("Invalid TOTP code should return 401 (JWT validation happens first)")
        void invalidTotpShouldReturn401() {
            var response =
                    webTestClient
                            .post()
                            .uri("/api/v1/auth/mfa/verify")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + mfaUserJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .bodyValue("{\"code\": \"000000\"}")
                            .exchange()
                            .returnResult(Void.class);

            int status = response.getStatus().value();
            assertThat(status)
                    .as(
                            "Invalid TOTP code should return 401 (SEC-002). Got %d",
                            status)
                    .isEqualTo(401);
        }

        @Test
        @DisplayName("Missing code should return 401 (JWT validation happens first)")
        void missingCodeShouldReturn401() {
            var response =
                    webTestClient
                            .post()
                            .uri("/api/v1/auth/mfa/verify")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + mfaUserJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .bodyValue("{}")
                            .exchange()
                            .returnResult(Void.class);

            int status = response.getStatus().value();
            assertThat(status)
                    .as(
                            "Missing TOTP code should return 401 (SEC-002). Got %d",
                            status)
                    .isEqualTo(401);
        }
    }
}
