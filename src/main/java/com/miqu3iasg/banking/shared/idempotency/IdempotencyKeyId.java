package com.miqu3iasg.banking.shared.idempotency;

import java.io.Serializable;
import java.util.Objects;

/**
 * Composite identifier for {@link IdempotencyKey}: the owning scope plus the client-supplied key.
 *
 * <p>The owner scope isolates keys between users (for user-initiated operations) and between users
 * and internal callers such as PIX/boleto webhooks.
 */
public class IdempotencyKeyId implements Serializable {

    /** Scope that owns this key (a user identifier or the shared system scope). */
    private String ownerId;

    /** Client-supplied idempotency key. */
    private String key;

    /** Creates an empty identifier for JPA. */
    protected IdempotencyKeyId() {}

    /**
     * Creates an identifier with the given owner scope and key.
     *
     * @param ownerScope the owner scope
     * @param keyValue the client-supplied key
     */
    public IdempotencyKeyId(String ownerScope, String keyValue) {
        this.ownerId = ownerScope;
        this.key = keyValue;
    }

    /**
     * Returns the owner scope.
     *
     * @return the owner scope
     */
    public String getOwnerId() {
        return ownerId;
    }

    /**
     * Returns the client-supplied key.
     *
     * @return the key
     */
    public String getKey() {
        return key;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof IdempotencyKeyId other)) {
            return false;
        }
        return Objects.equals(ownerId, other.ownerId) && Objects.equals(key, other.key);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ownerId, key);
    }
}
