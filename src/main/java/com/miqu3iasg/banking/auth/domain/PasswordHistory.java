package com.miqu3iasg.banking.auth.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

@Entity
@Table(
        name = "password_history",
        indexes = {
            @Index(name = "idx_pwd_hist_user_id", columnList = "user_id"),
            @Index(name = "idx_pwd_hist_created_at", columnList = "created_at")
        })
/** Class PasswordHistory. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PACKAGE)
@Builder
public class PasswordHistory {
    /** The Id. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** The User. */
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** The Password Hash. */
    @Column(name = "password_hash", nullable = false, length = 120)
    private String passwordHash;

    /** The Created At. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }
}
