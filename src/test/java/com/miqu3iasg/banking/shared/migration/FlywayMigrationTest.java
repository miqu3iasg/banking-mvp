package com.miqu3iasg.banking.shared.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Verifies the Flyway migrations against a real PostgreSQL 17 schema, including rows written by the
 * pre-migration schema.
 */
@Testcontainers
class FlywayMigrationTest {

    /** Fresh PostgreSQL 17 database for migration verification. */
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("banking_migration_test")
                    .withUsername("test")
                    .withPassword("test");

    /** JDBC access for inserting legacy rows and asserting migrated data. */
    private JdbcTemplate jdbcTemplate;

    /** Migrates to V13 and inserts rows using the legacy global idempotency and type schema. */
    @BeforeEach
    void prepareLegacySchema() {
        DriverManagerDataSource dataSource =
                new DriverManagerDataSource(
                        POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbcTemplate = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource).target("13").load().migrate();

        UUID accountId = UUID.randomUUID();
        jdbcTemplate.update(
                """
                INSERT INTO accounts
                    (id, account_number, type, holder_name, document_number, email)
                VALUES (?, '00000001', 'CHECKING', 'Legacy Holder', '52998224725',
                        'legacy@example.com')
                """,
                accountId);
        jdbcTemplate.update(
                """
                INSERT INTO transactions (account_id, type, amount, idempotency_key)
                VALUES (?, 'PIX', 10.00, 'legacy-pix-transaction')
                """,
                accountId);

        Timestamp now = Timestamp.from(Instant.now());
        Timestamp expires = Timestamp.from(Instant.now().plusSeconds(86400));
        insertLegacyKey("legacy-deposit", "DEPOSIT", now, expires);
        insertLegacyKey("legacy-pix-webhook", "PIX_WEBHOOK_PAYMENT", now, expires);
        insertLegacyKey("legacy-boleto-webhook", "BOLETO_WEBHOOK", now, expires);
    }

    private void insertLegacyKey(
            String key, String operationType, Timestamp createdAt, Timestamp expiresAt) {
        jdbcTemplate.update(
                """
                INSERT INTO idempotency_keys
                    (idempotency_key, response_body, operation_type, created_at, expires_at, status)
                VALUES (?, '{}', ?, ?, ?, 'COMPLETED')
                """,
                key,
                operationType,
                createdAt,
                expiresAt);
    }

    @Test
    void legacyKeysAreReclassifiedAndSchemaChangesApplyToLegacyRows() {
        DriverManagerDataSource dataSource =
                new DriverManagerDataSource(
                        POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());

        Flyway.configure().dataSource(dataSource).load().migrate();

        String depositOwner =
                jdbcTemplate.queryForObject(
                        "SELECT owner_id FROM idempotency_keys WHERE idempotency_key = ?",
                        String.class,
                        "legacy-deposit");
        String pixWebhookOwner =
                jdbcTemplate.queryForObject(
                        "SELECT owner_id FROM idempotency_keys WHERE idempotency_key = ?",
                        String.class,
                        "legacy-pix-webhook");
        String boletoWebhookOwner =
                jdbcTemplate.queryForObject(
                        "SELECT owner_id FROM idempotency_keys WHERE idempotency_key = ?",
                        String.class,
                        "legacy-boleto-webhook");
        assertThat(depositOwner).isEqualTo("legacy");
        assertThat(pixWebhookOwner).isEqualTo("system");
        assertThat(boletoWebhookOwner).isEqualTo("system");

        String paymentType =
                jdbcTemplate.queryForObject(
                        "SELECT type FROM transactions WHERE idempotency_key = ?",
                        String.class,
                        "legacy-pix-transaction");
        assertThat(paymentType).isEqualTo("DEBIT");

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO transactions
                                            (account_id, type, amount, idempotency_key)
                                        SELECT account_id, 'PIX', 1.00, 'new-pix-transaction'
                                        FROM transactions LIMIT 1
                                        """))
                .isInstanceOf(DataIntegrityViolationException.class);

        String indexDefinition =
                jdbcTemplate.queryForObject(
                        "SELECT indexdef FROM pg_indexes WHERE indexname = ?",
                        String.class,
                        "idx_transactions_idempotency");
        assertThat(indexDefinition).contains("account_id").contains("idempotency_key");

        Integer auditTables =
                jdbcTemplate.queryForObject(
                        """
                        SELECT COUNT(*) FROM information_schema.tables
                        WHERE table_name = 'shared_audit_log'
                        """,
                        Integer.class);
        Integer nextAttemptColumns =
                jdbcTemplate.queryForObject(
                        """
                        SELECT COUNT(*) FROM information_schema.columns
                        WHERE table_name = 'outbox_events' AND column_name = 'next_attempt_at'
                        """,
                        Integer.class);
        assertThat(auditTables).isEqualTo(1);
        assertThat(nextAttemptColumns).isEqualTo(1);

        Timestamp now = Timestamp.from(Instant.now());
        Timestamp expires = Timestamp.from(Instant.now().plusSeconds(86400));
        jdbcTemplate.update(
                """
                INSERT INTO idempotency_keys
                    (owner_id, idempotency_key, response_body, operation_type, created_at,
                     expires_at, status)
                VALUES ('user-1', 'shared-key', '{}', 'DEPOSIT', ?, ?, 'COMPLETED')
                """,
                now,
                expires);
        jdbcTemplate.update(
                """
                INSERT INTO idempotency_keys
                    (owner_id, idempotency_key, response_body, operation_type, created_at,
                     expires_at, status)
                VALUES ('user-2', 'shared-key', '{}', 'DEPOSIT', ?, ?, 'COMPLETED')
                """,
                now,
                expires);
        Integer sharedKeyRows =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM idempotency_keys WHERE idempotency_key = ?",
                        Integer.class,
                        "shared-key");
        assertThat(sharedKeyRows).isEqualTo(2);
    }
}
