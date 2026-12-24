package com.miqu3iasg.banking.auth.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.miqu3iasg.banking.auth.domain.AccountStatus;
import com.miqu3iasg.banking.auth.domain.Permission;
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
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Integration tests for {@link ApiKeyController}.
 *
 * <p>Verifies that API key management endpoints work correctly with JWT authentication and do not
 * throw {@link ClassCastException} when resolving the authenticated principal (SEC-005).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("auth-test")
@Testcontainers
class ApiKeyControllerIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("banking_auth_apikey_test")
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

    private String validJwt;

    private UUID testUserId;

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

        String uniqueEmail = "apikey-test-" + UUID.randomUUID() + "@example.com";

        // Look up the existing USER role (created by data migration)
        RoleEntity userRole =
                roleRepository.findByName(com.miqu3iasg.banking.auth.domain.Role.ROLE_USER)
                        .orElseGet(() -> {
                            RoleEntity r = new RoleEntity();
                            r.setName(com.miqu3iasg.banking.auth.domain.Role.ROLE_USER);
                            r.setPermissions(EnumSet.of(Permission.ACCOUNT_READ));
                            r.setMfaRequired(false);
                            return roleRepository.save(r);
                        });

        User user = new User();
        user.setEmail(uniqueEmail);
        user.setEmailHash("hash-" + UUID.randomUUID());
        user.setPasswordHash("hash");
        user.setStatus(AccountStatus.ACTIVE);
        user.setEmailVerified(true);
        user.setMfaEnabled(false);
        user.setRoles(new HashSet<>(Set.of(userRole)));
        user.setFailedLoginAttempts(0);
        user = userRepository.save(user);

        testUserId = user.getId();

        // Generate a JWT with ROLE_USER for this user (hasRole('USER') checks for ROLE_USER authority)
        validJwt =
                jwtService.generateAccessToken(
                        testUserId,
                        uniqueEmail,
                        Set.of("ROLE_USER"),
                        Map.of(),
                        AccountStatus.ACTIVE);
    }

    @Nested
    @DisplayName("SEC-005: ApiKeyController principal resolution")
    class PrincipalResolution {

        @Test
        @DisplayName("createApiKey should not throw ClassCastException with JWT authentication")
        void createApiKeyWithValidJwtShouldNotThrowClassCastException() {
            var response =
                    webTestClient
                            .post()
                            .uri("/api/v1/auth/api-keys")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + validJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(
                                    """
                            {
                              "name": "Test Key",
                              "description": "A test API key",
                              "scopes": ["ACCOUNT_READ"],
                              "allowedIps": [],
                              "expiresAt": null
                            }
                            """)
                            .exchange()
                            .returnResult(Void.class);

            int status = response.getStatus().value();
            assertThat(status)
                    .as(
                            "POST /api/v1/auth/api-keys should return 201, not 500 (SEC-005: ClassCastException on principal). Got %d",
                            status)
                    .isEqualTo(201);
        }

        @Test
        @DisplayName("listApiKeys should work with JWT authentication")
        void listApiKeysWithValidJwtShouldNotThrowClassCastException() {
            var response =
                    webTestClient
                            .get()
                            .uri("/api/v1/auth/api-keys")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + validJwt)
                            .exchange()
                            .returnResult(Void.class);

            int status = response.getStatus().value();
            assertThat(status)
                    .as(
                            "GET /api/v1/auth/api-keys should return 200, not 500 (SEC-005: ClassCastException on principal). Got %d",
                            status)
                    .isEqualTo(200);
        }
    }
}
