package com.miqu3iasg.banking.auth.api.dto;

import com.miqu3iasg.banking.auth.domain.Permission;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Class ApiKeySummaryResponse. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApiKeySummaryResponse {

    /** The Id. */
    private UUID id;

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

    /** The Revoked. */
    private boolean revoked;

    /** The Last Used At. */
    private Instant lastUsedAt;

    /** The Created At. */
    private Instant createdAt;
}
