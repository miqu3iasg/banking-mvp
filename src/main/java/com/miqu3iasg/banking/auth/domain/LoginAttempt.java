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
        name = "login_attempts",
        indexes = {
            @Index(name = "idx_login_attempts_user_id", columnList = "user_id"),
            @Index(name = "idx_login_attempts_ip_hash", columnList = "ip_hash"),
            @Index(name = "idx_login_attempts_created_at", columnList = "created_at"),
            @Index(name = "idx_login_attempts_ip_created", columnList = "ip_hash, created_at"),
            @Index(name = "idx_login_attempts_user_created", columnList = "user_id, created_at")
        })
/** Class LoginAttempt. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PACKAGE)
@Builder
public class LoginAttempt {
    /** The Id. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** The User. */
    @Column(name = "user_id")
    private UUID userId;

    /** The Email Hash. */
    @Column(name = "email_hash", length = 64)
    private String emailHash;

    /** The Ip Hash. */
    @Column(name = "ip_hash", nullable = false, length = 64)
    private String ipHash;

    /** The User Agent Hash. */
    @Column(name = "user_agent_hash", length = 64)
    private String userAgentHash;

    /** The Success. */
    @Column(name = "success", nullable = false)
    private boolean success;

    /** The Failure Reason. */
    @Column(name = "failure_reason", length = 50)
    private String failureReason;

    /** The False. */
    @Column(name = "locked_out", nullable = false)
    @Builder.Default
    private boolean lockedOut = false;

    /** The Created At. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }
}
