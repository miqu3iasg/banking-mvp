package com.miqu3iasg.banking.transaction.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miqu3iasg.banking.shared.audit.AuditLogRepository;
import com.miqu3iasg.banking.shared.outbox.OutboxEvent;
import com.miqu3iasg.banking.shared.outbox.OutboxProcessor;
import com.miqu3iasg.banking.shared.outbox.OutboxRepository;
import com.miqu3iasg.banking.shared.outbox.OutboxStatus;
import com.miqu3iasg.banking.transaction.domain.TransactionStatus;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import com.miqu3iasg.banking.transaction.service.TransactionCompletedEvent;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(
        properties = {
            "auth.encryption.key=MTIzNDU2Nzg5MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTI=",
            "efi.pix.client-id=fake-client-id",
            "efi.pix.client-secret=fake-client-secret",
            "efi.pix.certificate-path=classpath:test-cert.p12",
            "efi.pix.certificate-password=changeit",
            "efi.pix.sandbox=true",
            "efi.pix.response-timeout-in-seconds=30",
            "efi.pix.charge-expires-in-seconds=3600",
            "efi.pix.webhook-url=http://localhost:9999/webhook/pix",
            "efi.boleto.client-id=fake-client-id",
            "efi.boleto.client-secret=fake-client-secret",
            "efi.boleto.certificate-path=classpath:test-cert.p12",
            "efi.boleto.certificate-password=changeit",
            "efi.boleto.sandbox=true",
            "efi.boleto.response-timeout-in-seconds=30",
            "efi.boleto.notification-url=http://localhost:9999/webhook/boleto"
        })
/** Class TransactionAuditOutboxIntegrationTest. */
public class TransactionAuditOutboxIntegrationTest {

    /** The Container. */
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("banking_test")
                    .withUsername("test")
                    .withPassword("test")
                    .withReuse(true);

    /** The Outbox Processor. */
    @Autowired private OutboxProcessor outboxProcessor;

    /** The outboxRepository. */
    @Autowired private OutboxRepository outboxRepository;

    /** The auditLogRepository. */
    @Autowired private AuditLogRepository auditLogRepository;

    /** The objectMapper. */
    @Autowired private ObjectMapper objectMapper;

    /** Used to advance backoff in retry-exhaustion tests. */
    @Autowired private JdbcTemplate jdbcTemplate;

    /** The transactionAuditService. */
    @MockitoBean private TransactionAuditService transactionAuditService;

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("outbox.processor.enabled", () -> "true");
    }

    @BeforeEach
    public void setup() {
        outboxRepository.deleteAll();
        auditLogRepository.deleteAll();
    }

    @Test
    public void poolAndProcessWhenPayloadIsValidMarksEventProcessedAndCallsAuditService()
            throws Exception {
        // Arrange
        UUID txId = UUID.randomUUID();
        TransactionAuditRetryPayload payload =
                new TransactionAuditRetryPayload(
                        1,
                        txId.toString(),
                        UUID.randomUUID().toString(),
                        null,
                        TransactionType.CREDIT.name(),
                        TransactionStatus.COMPLETED.name(),
                        "100.00",
                        "BRL",
                        "REF123",
                        Instant.now().toString(),
                        "Test deposit");

        OutboxEvent event =
                OutboxEvent.of(
                        "TRANSACTION_AUDIT_RETRY",
                        txId.toString(),
                        objectMapper.writeValueAsString(payload));

        outboxRepository.save(event);

        // Act
        outboxProcessor.poolAndProcess();

        // Assert
        verify(transactionAuditService, times(1))
                .recordDeposit(any(TransactionCompletedEvent.class));

        OutboxEvent processedEvent = outboxRepository.findById(event.getId()).orElseThrow();
        assertEquals(OutboxStatus.PROCESSED, processedEvent.getStatus());
    }

    @Test
    public void poolAndProcessWhenServiceFailsMarksEventPendingAndIncrementsAttempts()
            throws Exception {
        // Arrange
        UUID txId = UUID.randomUUID();
        TransactionAuditRetryPayload payload =
                new TransactionAuditRetryPayload(
                        1,
                        txId.toString(),
                        UUID.randomUUID().toString(),
                        null,
                        TransactionType.CREDIT.name(),
                        TransactionStatus.COMPLETED.name(),
                        "100.00",
                        "BRL",
                        "REF123",
                        Instant.now().toString(),
                        "Test deposit");

        OutboxEvent event =
                OutboxEvent.of(
                        "TRANSACTION_AUDIT_RETRY",
                        txId.toString(),
                        objectMapper.writeValueAsString(payload));

        outboxRepository.save(event);

        doThrow(new RuntimeException("Transient error"))
                .when(transactionAuditService)
                .recordDeposit(any());

        // Act
        outboxProcessor.poolAndProcess();

        // Assert
        OutboxEvent updatedEvent = outboxRepository.findById(event.getId()).orElseThrow();
        assertEquals(OutboxStatus.PENDING, updatedEvent.getStatus());
        assertEquals(1, updatedEvent.getAttempts());
    }

    @Test
    public void poolAndProcessWhenPayloadIsMalformedMarksEventFailed() throws Exception {
        // Arrange
        OutboxEvent event =
                OutboxEvent.of(
                        "TRANSACTION_AUDIT_RETRY",
                        UUID.randomUUID().toString(),
                        "{ \"invalid\": \"json\" }");

        outboxRepository.save(event);

        // Act - process until MAX_ATTEMPTS is exhausted, clearing backoff between polls
        for (int i = 0; i < OutboxEvent.MAX_ATTEMPTS; i++) {
            outboxProcessor.poolAndProcess();
            makeRetriesDue();
        }

        // Assert
        OutboxEvent processedEvent = outboxRepository.findById(event.getId()).orElseThrow();
        assertEquals(OutboxStatus.FAILED, processedEvent.getStatus());
    }

    @Test
    public void poolAndProcessWhenAttemptsExhaustedMarksEventFailed() throws Exception {
        // Arrange
        UUID txId = UUID.randomUUID();
        TransactionAuditRetryPayload payload =
                new TransactionAuditRetryPayload(
                        1,
                        txId.toString(),
                        UUID.randomUUID().toString(),
                        null,
                        TransactionType.CREDIT.name(),
                        TransactionStatus.COMPLETED.name(),
                        "100.00",
                        "BRL",
                        "REF123",
                        Instant.now().toString(),
                        "Test deposit");

        OutboxEvent event =
                OutboxEvent.of(
                        "TRANSACTION_AUDIT_RETRY",
                        txId.toString(),
                        objectMapper.writeValueAsString(payload));

        outboxRepository.save(event);

        doThrow(new RuntimeException("Permanent error"))
                .when(transactionAuditService)
                .recordDeposit(any());

        // Act - simulate processing until exhausted, clearing backoff between polls
        for (int i = 0; i < 5; i++) {
            outboxProcessor.poolAndProcess();
            makeRetriesDue();
        }

        // Assert
        OutboxEvent processedEvent = outboxRepository.findById(event.getId()).orElseThrow();
        assertEquals(OutboxStatus.FAILED, processedEvent.getStatus());
    }
    private void makeRetriesDue() {
        jdbcTemplate.update(
                "UPDATE outbox_events SET next_attempt_at = now() - interval '1 minute'"
                        + " WHERE status = 'PENDING'");
    }

    @Test
    public void poolAndProcessDoesNotRetryBeforeBackoffElapses() throws Exception {
        UUID txId = UUID.randomUUID();
        TransactionAuditRetryPayload payload =
                new TransactionAuditRetryPayload(
                        1,
                        txId.toString(),
                        UUID.randomUUID().toString(),
                        null,
                        TransactionType.CREDIT.name(),
                        TransactionStatus.COMPLETED.name(),
                        "100.00",
                        "BRL",
                        "REF123",
                        Instant.now().toString(),
                        "Test deposit");

        OutboxEvent event =
                OutboxEvent.of(
                        "TRANSACTION_AUDIT_RETRY",
                        txId.toString(),
                        objectMapper.writeValueAsString(payload));
        outboxRepository.save(event);
        doThrow(new RuntimeException("Transient error"))
                .when(transactionAuditService)
                .recordDeposit(any());

        outboxProcessor.poolAndProcess();
        OutboxEvent afterFirstFailure = outboxRepository.findById(event.getId()).orElseThrow();
        outboxProcessor.poolAndProcess();

        OutboxEvent afterSecondPoll = outboxRepository.findById(event.getId()).orElseThrow();
        assertEquals(1, afterSecondPoll.getAttempts());
        assertEquals(afterFirstFailure.getNextAttemptAt(), afterSecondPoll.getNextAttemptAt());
        assertEquals(
                OutboxStatus.PENDING, afterSecondPoll.getStatus());
        verify(transactionAuditService, times(1)).recordDeposit(any());
    }

}
