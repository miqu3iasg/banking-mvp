package com.miqu3iasg.banking.shared.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Entity representing an outbox event in the {@code outbox_events} table.
 *
 * <p>Events are written in the same transaction as the business operation and dispatched
 * asynchronously by {@link OutboxProcessor}. Each event carries a type, aggregate identifier, JSON
 * payload, and status, with retry counting and exponential backoff for failed dispatches.
 *
 * <p>This class is not an aggregate root; it is an infrastructure record for guaranteed event
 * delivery.
 */
@Getter
@Entity
@Table(
        name = "outbox_events",
        indexes = {
            @Index(name = "idx_outbox_status_created", columnList = "status, created_at"),
            @Index(name = "idx_outbox_aggregate", columnList = "aggregate_id")
        })
/** Class OutboxEvent. */
public class OutboxEvent {

    /** Maximum number of delivery attempts before an event is marked FAILED. */
    public static final int MAX_ATTEMPTS = 3;

    /** The Id. */
    @Id
    @GeneratedValue(strategy = jakarta.persistence.GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    /** The Event Type. */
    @Column(name = "event_type", nullable = false, length = 100, updatable = false)
    private String eventType;

    /** The Aggregate. */
    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private String aggregateId;

    /** The Payload. */
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb", updatable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String payload;

    /** The Status. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private OutboxStatus status;

    /** The Attempts. */
    @Column(name = "attempts", nullable = false)
    private int attempts;

    /** The Last Attempt At. */
    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    /** The Processed At. */
    @Column(name = "processed_at")
    private Instant processedAt;

    /** The Created At. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OutboxEvent() {}

    /**
     * Creates a new PENDING outbox event.
     *
     * @param eventType the event type, never {@code null}
     * @param aggregateId the aggregate identifier, never {@code null}
     * @param payload the JSON payload, never {@code null}
     * @return a new {@link OutboxEvent} instance
     */
    public static OutboxEvent of(String eventType, String aggregateId, String payload) {
        OutboxEvent event = new OutboxEvent();
        event.eventType = eventType;
        event.aggregateId = aggregateId;
        event.payload = payload;
        event.status = OutboxStatus.PENDING;
        event.attempts = 0;
        event.createdAt = Instant.now();
        return event;
    }

    /** Marks this event as processed. */
    public void markProcessed() {
        this.attempts++;
        this.lastAttemptAt = Instant.now();
        this.status = OutboxStatus.PROCESSED;
        this.processedAt = Instant.now();
    }

    /**
     * Records a failed delivery attempt. If the maximum number of attempts is reached, the event is
     * marked FAILED.
     */
    public void markAttemptFailed() {
        this.attempts++;
        this.lastAttemptAt = Instant.now();

        if (this.attempts >= MAX_ATTEMPTS) {
            this.status = OutboxStatus.FAILED;
        }
    }

    /**
     * Checks whether the event has exhausted all delivery attempts.
     *
     * @return {@code true} if attempts >= MAX_ATTEMPTS
     */
    public boolean isExhausted() {
        return this.attempts >= MAX_ATTEMPTS;
    }

    /**
     * Checks whether the event is still pending delivery.
     *
     * @return {@code true} if status is PENDING
     */
    public boolean isPending() {
        return this.status == OutboxStatus.PENDING;
    }
}
