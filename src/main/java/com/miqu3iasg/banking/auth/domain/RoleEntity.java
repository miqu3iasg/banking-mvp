package com.miqu3iasg.banking.auth.domain;

import jakarta.persistence.*;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import lombok.*;

@Entity
@Table(
        name = "roles",
        indexes = {@Index(name = "idx_roles_name", columnList = "name", unique = true)})
/** Class RoleEntity. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PACKAGE)
@Builder
public class RoleEntity {

    /** The Name. */
    @ElementCollection(targetClass = Permission.class, fetch = FetchType.LAZY)
    @CollectionTable(name = "role_permissions", joinColumns = @JoinColumn(name = "role_id"))
    @Column(name = "permission")
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private Set<Permission> permissions = EnumSet.noneOf(Permission.class);

    /** The Id. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** The Name. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, unique = true, length = 30)
    private Role name;

    /** The Description. */
    @Column(length = 200)
    private String description;

    /** The False. */
    @Column(name = "mfa_required", nullable = false)
    @Builder.Default
    private boolean mfaRequired = false;

    public Role getName() {
        return name;
    }

    public boolean isMfaRequired() {
        return mfaRequired;
    }
}
