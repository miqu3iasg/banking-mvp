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
        name = "refresh_tokens",
        indexes = {
            @Index(name = "idx_refresh_token_token_hash", columnList = "token_hash", unique = true),
            @Index(name = "idx_refresh_token_user_id", columnList = "user_id"),
            @Index(name = "idx_refresh_token_family_id", columnList = "family_id"),
            @Index(name = "idx_refresh_token_expires_at", columnList = "expires_at"),
            @Index(
                    name = "idx_refresh_token_family_revoked",
                    columnList = "family_id, revoked, expires_at")
        })
/** Class RefreshToken. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PACKAGE)
@Builder
public class RefreshToken {
    /** The Id. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** The Token Hash. */
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    /** The User. */
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** The Family. */
    @Column(name = "family_id", nullable = false)
    private UUID familyId;

    /** The Device Fingerprint. */
    @Column(name = "device_fingerprint", length = 128)
    private String deviceFingerprint;

    /** The Ip Hash. */
    @Column(name = "ip_hash", length = 64)
    private String ipHash;

    /** The User Agent Hash. */
    @Column(name = "user_agent_hash", length = 64)
    private String userAgentHash;

    /** The False. */
    @Column(name = "revoked", nullable = false)
    @Builder.Default
    private boolean revoked = false;

    /** The Revoked At. */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    /** The Revoked Reason. */
    @Column(name = "revoked_reason", length = 50)
    private String revokedReason;

    /** The Replaced By Token. */
    @Column(name = "replaced_by_token_id")
    private UUID replacedByTokenId;

    /** The Expires At. */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** The Created At. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** The Last Used At. */
    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    /** The Created From Ip Hash. */
    @Column(name = "created_from_ip_hash", length = 64)
    private String createdFromIpHash;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    public boolean isValid() {
        return !revoked && !isExpired();
    }
}
