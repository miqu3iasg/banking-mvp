package com.miqu3iasg.banking.shared.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Entity representing an audit log entry in the {@code shared_audit_log} table.
 *
 * <p>Records who performed what action on which entity, with before/after JSON snapshots for
 * traceability. Entries are immutable after creation.
 */
@Getter
@Entity(name = "SharedAuditLog")
@Table(
        name = "shared_audit_log",
        indexes = {
            @Index(name = "idx_audit_entity", columnList = "entity_type, entity_id"),
            @Index(name = "idx_audit_actor", columnList = "actor_id"),
            @Index(name = "idx_audit_created_at", columnList = "created_at")
        })
/** Class AuditLog. */
public class AuditLog {
    /** The Id. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** The Entity Type. */
    @Column(name = "entity_type", nullable = false, length = 50)
    private String entityType;

    /** The Entity. */
    @Column(name = "entity_id", nullable = false)
    private UUID entityId;

    /** The Action. */
    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 20)
    private AuditAction action;

    /** The user or system component that triggered the change. */
    @Column(name = "actor_id")
    private UUID actorId;

    /** The Description. */
    @Column(name = "description", length = 500)
    private String description;

    /** The Before Data. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "before_data", columnDefinition = "jsonb")
    private String beforeData;

    /** The After Data. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "after_data", columnDefinition = "jsonb")
    private String afterData;

    /** The Created At. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AuditLog() {}

    /**
     * Creates a new {@link AuditLog} entry.
     *
     * @param entityType the type of the audited entity
     * @param entityId the identifier of the audited entity
     * @param action the action performed
     * @param actorId the actor who performed the action, or {@code null}
     * @param description a human-readable description
     * @param beforeData JSON snapshot before the change, or {@code null}
     * @param afterData JSON snapshot after the change, or {@code null}
     * @return a new {@link AuditLog} instance
     */
    public static AuditLog of(
            String entityType,
            UUID entityId,
            AuditAction action,
            UUID actorId,
            String description,
            String beforeData,
            String afterData) {
        AuditLog entry = new AuditLog();
        entry.entityType = entityType;
        entry.entityId = entityId;
        entry.action = action;
        entry.actorId = actorId;
        entry.description = description;
        entry.beforeData = beforeData;
        entry.afterData = afterData;
        entry.createdAt = Instant.now();
        return entry;
    }
}
