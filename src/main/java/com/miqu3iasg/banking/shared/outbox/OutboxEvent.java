package com.miqu3iasg.banking.shared.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Entity representing an outbox event in the {@code outbox_events} table.
 *
 * <p>Events are written in the same transaction as the business operation (see {@code
 * TransactionEventListener}) and dispatched asynchronously by {@link OutboxProcessor}. Each event
 * carries a type, aggregate identifier, JSON payload, and status, with retry counting for failed
 * dispatches.
 *
 * <p>Delivery is <em>at least once</em>: a dispatcher may run more than once for the same event
 * (for example when the outcome commit fails after the side effect succeeded), so implementations
 * must be idempotent.
 *
 * <p>After a failed attempt the next eligible instant is stored in {@code nextAttemptAt} with
 * exponential backoff ({@code 10s * 2^(attempts-1)}). After {@link #MAX_ATTEMPTS} recorded attempts
 * the event becomes {@link OutboxStatus#FAILED} and is never retried.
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
public class OutboxEvent {

    /** Maximum number of delivery attempts before an event is marked FAILED. */
    public static final int MAX_ATTEMPTS = 3;

    /** Base delay before the first retry; doubled for each subsequent failed attempt. */
    public static final Duration BASE_BACKOFF = Duration.ofSeconds(10);

    /** Identifier assigned by the database on persist; used in dispatch logs. */
    @Id
    @GeneratedValue(strategy = jakarta.persistence.GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    /** Dispatch key; must equal an {@link OutboxEventDispatcher#eventType()}. Max 100 chars. */
    @Column(name = "event_type", nullable = false, length = 100, updatable = false)
    private String eventType;

    /**
     * Identifier of the aggregate that produced the event, stored as text for tracing. It is not a
     * foreign key, so a deleted aggregate does not break delivery.
     */
    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private String aggregateId;

    /**
     * Serialized event body stored as {@code jsonb}; the dispatcher decides how to deserialize it.
     * Must be valid JSON, otherwise the insert fails before the business transaction commits.
     */
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb", updatable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String payload;

    /**
     * Delivery state. The processor only selects {@link OutboxStatus#PENDING}; the other two are
     * terminal.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private OutboxStatus status;

    /**
     * Number of dispatch attempts recorded so far. Incremented on both success and failure, so it
     * counts attempts rather than failures.
     */
    @Column(name = "attempts", nullable = false)
    private int attempts;

    /** Instant of the most recent attempt, success or failure. */
    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    /**
     * Earliest instant the processor may retry this event. {@code null} for a new event or after
     * success; set on failure according to the exponential backoff.
     */
    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    /** Instant the event was marked {@link OutboxStatus#PROCESSED}; {@code null} until then. */
    @Column(name = "processed_at")
    private Instant processedAt;

    /**
     * Creation instant used to order the batch oldest-first. Set by {@link #of} rather than by
     * auditing, because this entity does not extend {@code AuditableEntity}.
     */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Required by JPA; produces an unpersisted event with every field unset. */
    protected OutboxEvent() {}

    /**
     * Creates a new {@link OutboxStatus#PENDING} event with zero attempts.
     *
     * <p>Timestamps come from {@link Instant#now()}, so this factory is not clock-injectable.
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

    /**
     * Marks this event as successfully dispatched.
     *
     * <p>Also increments {@link #attempts} and records {@link #lastAttemptAt}, so a successful
     * retry is visible in the attempt count. The state is terminal: nothing moves a processed event
     * back to pending.
     */
    public void markProcessed() {
        this.attempts++;
        this.lastAttemptAt = Instant.now();
        this.status = OutboxStatus.PROCESSED;
        this.processedAt = Instant.now();
        this.nextAttemptAt = null;
    }

    /**
     * Records a failed delivery attempt.
     *
     * <p>Stays {@link OutboxStatus#PENDING} while attempts remain, so the next poll retries it.
     * Once {@link #attempts} reaches {@link #MAX_ATTEMPTS} the event becomes {@link
     * OutboxStatus#FAILED} and the processor stops selecting it.
     */
    public void markAttemptFailed() {
        Instant now = Instant.now();
        this.attempts++;
        this.lastAttemptAt = now;

        if (this.attempts >= MAX_ATTEMPTS) {
            this.status = OutboxStatus.FAILED;
            this.nextAttemptAt = null;
        } else {
            long backoffSeconds = BASE_BACKOFF.toSeconds() * (1L << (this.attempts - 1));
            this.nextAttemptAt = now.plusSeconds(backoffSeconds);
        }
    }

    /**
     * Checks whether the event has exhausted all delivery attempts.
     *
     * @return {@code true} if {@code attempts >= MAX_ATTEMPTS}
     */
    public boolean isExhausted() {
        return this.attempts >= MAX_ATTEMPTS;
    }

    /**
     * Checks whether the event is still pending delivery.
     *
     * @return {@code true} if status is {@link OutboxStatus#PENDING}
     */
    public boolean isPending() {
        return this.status == OutboxStatus.PENDING;
    }
}
