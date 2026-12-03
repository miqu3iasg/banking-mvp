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
        name = "mfa_backup_codes",
        indexes = {
            @Index(name = "idx_mfa_backup_user_id", columnList = "user_id"),
            @Index(name = "idx_mfa_backup_code_hash", columnList = "code_hash")
        })
/** Class MfaBackupCode. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PACKAGE)
@Builder
public class MfaBackupCode {
    /** The Id. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** The User. */
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** The Code Hash. */
    @Column(name = "code_hash", nullable = false, unique = true, length = 64)
    private String codeHash;

    /** The False. */
    @Column(name = "used", nullable = false)
    @Builder.Default
    private boolean used = false;

    /** The Used At. */
    @Column(name = "used_at")
    private Instant usedAt;

    /** The Created At. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public void markUsed() {
        this.used = true;
        this.usedAt = Instant.now();
    }
}
