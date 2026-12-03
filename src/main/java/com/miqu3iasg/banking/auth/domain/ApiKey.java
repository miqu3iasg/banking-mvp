package com.miqu3iasg.banking.auth.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "api_keys",
        indexes = {
            @Index(name = "idx_api_key_key_hash", columnList = "key_hash", unique = true),
            @Index(name = "idx_api_key_owner_id", columnList = "owner_id"),
            @Index(name = "idx_api_key_expires_at", columnList = "expires_at"),
            @Index(name = "idx_api_key_key_prefix", columnList = "key_prefix")
        })
/** Class ApiKey. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PACKAGE)
@Builder
public class ApiKey {
    /** The Id. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** The Key Hash. */
    @Column(name = "key_hash", nullable = false, unique = true, length = 64)
    private String keyHash;

    /** The Key Prefix. */
    @Column(name = "key_prefix", nullable = false, length = 8)
    private String keyPrefix;

    /** The Owner. */
    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    /** The Name. */
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /** The Description. */
    @Column(length = 200)
    private String description;

    /** The Name. */
    @ElementCollection(targetClass = Permission.class, fetch = FetchType.LAZY)
    @CollectionTable(name = "api_key_scopes", joinColumns = @JoinColumn(name = "api_key_id"))
    @Column(name = "scope")
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private Set<Permission> scopes = EnumSet.noneOf(Permission.class);

    /** The Name. */
    @ElementCollection(targetClass = String.class, fetch = FetchType.LAZY)
    @CollectionTable(name = "api_key_allowed_ips", joinColumns = @JoinColumn(name = "api_key_id"))
    @Column(name = "allowed_ip")
    @Builder.Default
    private Set<String> allowedIps = new HashSet<>();

    /** The Expires At. */
    @Column(name = "expires_at")
    private Instant expiresAt;

    /** The False. */
    @Column(name = "revoked", nullable = false)
    @Builder.Default
    private boolean revoked = false;

    /** The Revoked At. */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    /** The Revoked Reason. */
    @Column(name = "revoked_reason", length = 200)
    private String revokedReason;

    /** The Last Used At. */
    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    /** The Created At. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** The Rotated From Key. */
    @Column(name = "rotated_from_key_id")
    private UUID rotatedFromKeyId;

    /** The Rotation Grace Period End. */
    @Column(name = "rotation_grace_period_end")
    private Instant rotationGracePeriodEnd;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public boolean isExpired() {
        return expiresAt != null && Instant.now().isAfter(expiresAt);
    }

    public boolean isInRotationGracePeriod() {
        return rotationGracePeriodEnd != null && Instant.now().isBefore(rotationGracePeriodEnd);
    }

    public boolean isValid() {
        return !revoked && !isExpired();
    }
}
