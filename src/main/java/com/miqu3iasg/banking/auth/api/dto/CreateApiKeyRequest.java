package com.miqu3iasg.banking.auth.api.dto;

import com.miqu3iasg.banking.auth.domain.Permission;
import java.time.Instant;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Class CreateApiKeyRequest. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateApiKeyRequest {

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
}
