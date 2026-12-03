package com.miqu3iasg.banking.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "audit_log",
        indexes = {
            @Index(name = "idx_audit_user_id", columnList = "user_id"),
            @Index(name = "idx_audit_event_type", columnList = "event_type"),
            @Index(name = "idx_audit_trace_id", columnList = "trace_id"),
            @Index(name = "idx_audit_auth_created_at", columnList = "created_at"),
            @Index(name = "idx_audit_outcome", columnList = "outcome"),
            @Index(name = "idx_audit_user_agent_hash", columnList = "user_agent_hash")
        })
/** Class AuditLog. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PACKAGE)
@Builder
public class AuditLog {
    /** The Id. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** The Event Type. */
    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    /** The User. */
    @Column(name = "user_id")
    private UUID userId;

    /** The User Hash. */
    @Column(name = "user_id_hash", length = 64)
    private String userIdHash;

    /** The Email Hash. */
    @Column(name = "email_hash", length = 64)
    private String emailHash;

    /** The Ip Hash. */
    @Column(name = "ip_hash", length = 64)
    private String ipHash;

    /** The User Agent Hash. */
    @Column(name = "user_agent_hash", length = 64)
    private String userAgentHash;

    /** The Outcome. */
    @Column(name = "outcome", nullable = false, length = 20)
    private String outcome;

    /** The Failure Reason. */
    @Column(name = "failure_reason", length = 50)
    private String failureReason;

    /** The Details. */
    @Column(length = 1000)
    private String details;

    /** The Trace. */
    @Column(name = "trace_id", length = 64)
    private String traceId;

    /** The Span. */
    @Column(name = "span_id", length = 32)
    private String spanId;

    /** The Session. */
    @Column(name = "session_id", length = 64)
    private String sessionId;

    /** The Resource Type. */
    @Column(name = "resource_type", length = 50)
    private String resourceType;

    /** The Resource. */
    @Column(name = "resource_id", length = 100)
    private String resourceId;

    /** The Old Value. */
    @Column(name = "old_value", length = 500)
    private String oldValue;

    /** The New Value. */
    @Column(name = "new_value", length = 500)
    private String newValue;

    /** The False. */
    @Column(name = "mfa_required", nullable = false)
    @Builder.Default
    private boolean mfaRequired = false;

    /** The False. */
    @Column(name = "mfa_completed", nullable = false)
    @Builder.Default
    private boolean mfaCompleted = false;

    /** The Impersonator. */
    @Column(name = "impersonator_id")
    private UUID impersonatorId;

    /** The Created At. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }
}
