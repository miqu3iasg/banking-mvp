package com.miqu3iasg.banking.auth.api.dto;

import com.miqu3iasg.banking.auth.domain.Permission;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Class RotateApiKeyResponse. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RotateApiKeyResponse {

    /** The Id. */
    private UUID id;

    /** The Raw Key. */
    private String rawKey;

    /** The Key Prefix. */
    private String keyPrefix;

    /** The Name. */
    private String name;

    /** The Description. */
    private String description;

    /** The Scopes. */
    private Set<Permission> scopes;

    /** The Allowed Ips. */
    private Set<String> allowedIps;

    /** The Expires At. */
    private Instant expiresAt;

    /** The Created At. */
    private Instant createdAt;

    /** The Rotation Grace Period End. */
    private Instant rotationGracePeriodEnd;
}
