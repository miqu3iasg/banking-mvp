package com.miqu3iasg.banking.pix.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.domain.AccountType;
import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.auth.domain.AccountStatus;
import com.miqu3iasg.banking.auth.domain.RoleEntity;
import com.miqu3iasg.banking.auth.domain.User;
import com.miqu3iasg.banking.auth.repository.RoleRepository;
import com.miqu3iasg.banking.auth.repository.UserRepository;
import com.miqu3iasg.banking.auth.security.JwtService;
import com.miqu3iasg.banking.pix.api.dto.RegisterPixKeyRequest;
import com.miqu3iasg.banking.pix.domain.PixKeyType;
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
 * Integration tests for PIX key ownership verification (SEC-001).
 *
 * <p>Verifies that authenticated users cannot register, list, or delete PIX keys on accounts they
 * do not own (BOLA vulnerability).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("auth-test")
@TestPropertySource(properties = {
    "efi.webclient.enabled=true",
    "efi.pix.client-id=fake-client-id",
    "efi.pix.client-secret=fake-client-secret",
    "efi.pix.certificate-path=classpath:test-cert.p12",
    "efi.pix.certificate-password=changeit",
    "efi.pix.webhook-url=http://localhost:9999/webhook/pix",
    "efi.pix.sandbox=true",
    "efi.pix.charge-expires-in-seconds=3600",
    "efi.pix.response-timeout-in-seconds=30",
    "efi.pix.base-url-override=fake-url",
    "efi.boleto.client-id=fake-client-id",
    "efi.boleto.client-secret=fake-client-secret",
    "efi.boleto.certificate-path=classpath:test-cert.p12",
    "efi.boleto.certificate-password=changeit",
    "efi.boleto.sandbox=true",
    "efi.boleto.response-timeout-in-seconds=30",
    "efi.boleto.notification-url=http://localhost:9999/webhook/boleto",
})
@Testcontainers
class PixKeyBolAIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("banking_pix_bola_test")
                    .withUsername("test")
                    .withPassword("test")
                    .withReuse(true);

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379).withReuse(true);

    @LocalServerPort private int port;

    @Autowired private JwtService jwtService;

    @Autowired private UserRepository userRepository;

    @Autowired private AccountRepository accountRepository;

    @Autowired private RoleRepository roleRepository;

    private WebTestClient webTestClient;

    private String userAJwt;
    private String userBJwt;
    private UUID userAId;
    private UUID userBId;
    private UUID userAAccountId;
    private UUID userBAccountId;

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
                            r.setMfaRequired(false);
                            return roleRepository.save(r);
                        });

        // Create user A
        String emailA = "user-a-" + UUID.randomUUID() + "@example.com";
        User userA = new User();
        userA.setEmail(emailA);
        userA.setEmailHash("hash-a-" + UUID.randomUUID());
        userA.setPasswordHash("hash");
        userA.setStatus(AccountStatus.ACTIVE);
        userA.setEmailVerified(true);
        userA.setMfaEnabled(false);
        userA.setRoles(new HashSet<>(Set.of(userRole)));
        userA.setFailedLoginAttempts(0);
        userA = userRepository.save(userA);
        userAId = userA.getId();

        // Create user B
        String emailB = "user-b-" + UUID.randomUUID() + "@example.com";
        User userB = new User();
        userB.setEmail(emailB);
        userB.setEmailHash("hash-b-" + UUID.randomUUID());
        userB.setPasswordHash("hash");
        userB.setStatus(AccountStatus.ACTIVE);
        userB.setEmailVerified(true);
        userB.setMfaEnabled(false);
        userB.setRoles(new HashSet<>(Set.of(userRole)));
        userB.setFailedLoginAttempts(0);
        userB = userRepository.save(userB);
        userBId = userB.getId();

        // Generate JWTs
        userAJwt =
                jwtService.generateAccessToken(
                        userAId, emailA, Set.of("ROLE_USER"), Map.of(), AccountStatus.ACTIVE);
        userBJwt =
                jwtService.generateAccessToken(
                        userBId, emailB, Set.of("ROLE_USER"), Map.of(), AccountStatus.ACTIVE);

        // Create accounts owned by each user
        java.util.Random random = new java.util.Random();
        String accNumA = String.format("%08d", random.nextInt(100000000));
        String accNumB = String.format("%08d", random.nextInt(100000000));
        String docA = String.format("%011d", random.nextInt(1000000000));
        String docB = String.format("%011d", random.nextInt(1000000000));
        Account accountA = Account.open(
                accNumA, AccountType.CHECKING, "User A Holder", docA, "a@example.com");
        accountA.setCreatedBy(userAId);
        userAAccountId = accountRepository.save(accountA).getId();

        Account accountB = Account.open(
                accNumB, AccountType.CHECKING, "User B Holder", docB, "b@example.com");
        accountB.setCreatedBy(userBId);
        userBAccountId = accountRepository.save(accountB).getId();
    }

    @Nested
    @DisplayName("SEC-001: PIX Key BOLA - cross-user access must be rejected")
    class BolATests {

        @Test
        @DisplayName("User A cannot register a PIX key on User B's account")
        void userACannotRegisterPixKeyOnUserBAccount() {
            var response =
                    webTestClient
                            .post()
                            .uri("/pix/accounts/{accountId}/keys", userBAccountId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userAJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(
                                    """
                            {
                              "keyType": "RANDOM",
                              "keyValue": null
                            }
                            """)
                            .exchange()
                            .returnResult(Void.class);

            int status = response.getStatus().value();
            assertThat(status)
                    .as(
                            "User A should not be able to register PIX key on User B's account (SEC-001 BOLA). Got %d, expected 404",
                            status)
                    .isEqualTo(404);
        }

        @Test
        @DisplayName("User A cannot list PIX keys for User B's account")
        void userACannotListPixKeysForUserBAccount() {
            var response =
                    webTestClient
                            .get()
                            .uri("/pix/accounts/{accountId}/keys", userBAccountId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userAJwt)
                            .exchange()
                            .returnResult(Void.class);

            int status = response.getStatus().value();
            assertThat(status)
                    .as(
                            "User A should not be able to list PIX keys for User B's account (SEC-001 BOLA). Got %d, expected 404",
                            status)
                    .isEqualTo(404);
        }

        @Test
        @DisplayName("User A cannot delete PIX keys from User B's account")
        void userACannotDeletePixKeyFromUserBAccount() {
            var response =
                    webTestClient
                            .delete()
                            .uri("/pix/accounts/{accountId}/keys/{keyId}", userBAccountId, UUID.randomUUID())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userAJwt)
                            .exchange()
                            .returnResult(Void.class);

            int status = response.getStatus().value();
            assertThat(status)
                    .as(
                            "User A should not be able to delete PIX key from User B's account (SEC-001 BOLA). Got %d, expected 404",
                            status)
                    .isEqualTo(404);
        }
    }
}
