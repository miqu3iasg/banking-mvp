package com.miqu3iasg.banking.shared.idempotency;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionCallbackWithoutResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Integration tests for idempotency key atomicity (SEC-004).
 *
 * <p>Verifies that {@link IdempotencyService#completeKey} participates in the caller's transaction
 * rather than committing independently via {@code Propagation.REQUIRES_NEW}. Per ADR-010, key
 * completion must happen inside the caller's transaction so that a business transaction rollback
 * also rolls back the idempotency key completion.
 */
@SpringBootTest
@ActiveProfiles("integration-test")
@Testcontainers
class IdempotencyAtomicityTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("banking_idem_test")
                    .withUsername("test")
                    .withPassword("test")
                    .withReuse(true);

    @Autowired private IdempotencyService idempotencyService;

    @Autowired private IdempotencyKeyRepository repository;

    @Autowired private PlatformTransactionManager transactionManager;

    @Autowired private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("outbox.processor.enabled", () -> "false");
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM idempotency_keys");
    }

    @Test
    @DisplayName("SEC-004: completeKey is rolled back when caller's transaction rolls back")
    void completeKeyRolledBackWithCallerTransaction() {
        String ownerId = "user-" + UUID.randomUUID();
        String key = "key-" + UUID.randomUUID();

        // Claim the key (uses REQUIRES_NEW, commits independently)
        boolean claimed = idempotencyService.claimKey(ownerId, key, "TEST_OP");
        assertThat(claimed).isTrue();

        // Verify key is PENDING
        Optional<IdempotencyKey> record =
                repository.findByOwnerIdAndKey(ownerId, key);
        assertThat(record).isPresent();
        assertThat(record.get().getStatus()).isEqualTo(IdempotencyKeyStatus.PENDING);

        // Call completeKey within a transaction that rolls back
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);

        txTemplate.execute(
                (TransactionCallback<Void>)
                        status -> {
                            idempotencyService.completeKey(
                                    ownerId, key, "TEST_OP", "{\"result\":\"ok\"}");
                            status.setRollbackOnly();
                            return null;
                        });

        // After the fix (completeKey joins caller's transaction), the key should be PENDING
        // because the rollback undid the completion. With REQUIRES_NEW (current bug), the key
        // was committed independently and remains COMPLETED.
        record = repository.findByOwnerIdAndKey(ownerId, key);
        assertThat(record).isPresent();
        assertThat(record.get().getStatus())
                .as("After transaction rollback, key should be PENDING (re-claimable), not COMPLETED")
                .isEqualTo(IdempotencyKeyStatus.PENDING);
    }
}
