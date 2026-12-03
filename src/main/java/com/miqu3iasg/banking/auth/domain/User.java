package com.miqu3iasg.banking.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(
        name = "users",
        indexes = {
            @Index(name = "idx_users_email", columnList = "email", unique = true),
            @Index(name = "idx_users_status", columnList = "status"),
            @Index(name = "idx_users_created_at", columnList = "created_at")
        })
/** Class User. */
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PACKAGE)
@Getter
@Setter
@Builder
public class User {
    /** The Id. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** The Email. */
    @Column(nullable = false, unique = true, length = 320)
    private String email;

    /** The Email Hash. */
    @Column(name = "email_hash", nullable = false, unique = true, length = 64)
    private String emailHash;

    /** The Password Hash. */
    @Column(name = "password_hash", length = 120)
    private String passwordHash;

    /** The Pending Verification. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private AccountStatus status = AccountStatus.PENDING_VERIFICATION;

    /** The False. */
    @Column(name = "email_verified", nullable = false)
    @Builder.Default
    private boolean emailVerified = false;

    /** The False. */
    @Column(name = "mfa_enabled", nullable = false)
    @Builder.Default
    private boolean mfaEnabled = false;

    /** The Mfa Secret. */
    @Column(name = "mfa_secret", length = 512)
    private String mfaSecret;

    /** The fetch. */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    /** The Default. */
    @Builder.Default
    private Set<RoleEntity> roles = new HashSet<>();

    /** The Default. */
    @Column(name = "failed_login_attempts")
    @Builder.Default
    private int failedLoginAttempts = 0;

    /** The Locked Until. */
    @Column(name = "locked_until")
    private Instant lockedUntil;

    /** The Last Login At. */
    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    /** The Password Changed At. */
    @Column(name = "password_changed_at")
    private Instant passwordChangedAt;

    /** The Password Expires At. */
    @Column(name = "password_expires_at")
    private Instant passwordExpiresAt;

    /** The False. */
    @Column(name = "force_password_reset", nullable = false)
    @Builder.Default
    private boolean forcePasswordReset = false;

    /** The Suspension Reason. */
    @Column(name = "suspension_reason", length = 500)
    private String suspensionReason;

    /** The Suspension Timestamp. */
    @Column(name = "suspension_timestamp")
    private Instant suspensionTimestamp;

    /** The False. */
    @Column(name = "consent_email", nullable = false)
    @Builder.Default
    private boolean consentEmail = false;

    /** The Consent Timestamp. */
    @Column(name = "consent_timestamp")
    private Instant consentTimestamp;

    /** The Created At. */
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** The Updated At. */
    @LastModifiedDate
    @Column(name = "updated_at")
    private Instant updatedAt;

    /** The Version. */
    @Version private Long version;

    public boolean isLocked() {
        return lockedUntil != null && Instant.now().isBefore(lockedUntil);
    }

    public boolean isPasswordExpired() {
        return passwordExpiresAt != null && Instant.now().isAfter(passwordExpiresAt);
    }

    public void incrementFailedAttempts() {
        this.failedLoginAttempts++;
    }

    public void resetFailedAttempts() {
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
    }

    public void lock(Instant until) {
        this.lockedUntil = until;
    }

    public void unlock() {
        this.lockedUntil = null;
        this.failedLoginAttempts = 0;
    }
}
