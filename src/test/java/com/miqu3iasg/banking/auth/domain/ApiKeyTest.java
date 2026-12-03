package com.miqu3iasg.banking.auth.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Class ApiKeyTest. */
class ApiKeyTest {

    @Test
    void isExpiredWhenExpiresAtInFutureReturnsFalse() {
        ApiKey apiKey = new ApiKey();
        apiKey.setExpiresAt(Instant.now().plusSeconds(3600));

        assertFalse(apiKey.isExpired());
    }

    @Test
    void isExpiredWhenExpiresAtInPastReturnsTrue() {
        ApiKey apiKey = new ApiKey();
        apiKey.setExpiresAt(Instant.now().minusSeconds(3600));

        assertTrue(apiKey.isExpired());
    }

    @Test
    void isInRotationGracePeriodWhenWithinGraceWindowReturnsTrue() {
        ApiKey apiKey = new ApiKey();
        apiKey.setRotationGracePeriodEnd(Instant.now().plusSeconds(3600));

        assertTrue(apiKey.isInRotationGracePeriod());
    }

    @Test
    void isInRotationGracePeriodWhenOutsideGraceWindowReturnsFalse() {
        ApiKey apiKey = new ApiKey();
        apiKey.setRotationGracePeriodEnd(Instant.now().minusSeconds(3600));

        assertFalse(apiKey.isInRotationGracePeriod());
    }

    @Test
    void isValidWhenNotRevokedAndNotExpiredReturnsTrue() {
        ApiKey apiKey = new ApiKey();
        apiKey.setRevoked(false);
        apiKey.setExpiresAt(Instant.now().plusSeconds(3600));

        assertTrue(apiKey.isValid());
    }

    @Test
    void isValidWhenRevokedReturnsFalse() {
        ApiKey apiKey = new ApiKey();
        apiKey.setRevoked(true);
        apiKey.setExpiresAt(Instant.now().plusSeconds(3600));

        assertFalse(apiKey.isValid());
    }

    @Test
    void isValidWhenExpiredReturnsFalse() {
        ApiKey apiKey = new ApiKey();
        apiKey.setRevoked(false);
        apiKey.setExpiresAt(Instant.now().minusSeconds(3600));

        assertFalse(apiKey.isValid());
    }

    @Test
    void builderCreatesValidApiKey() {
        UUID id = UUID.randomUUID();

        UUID ownerId = UUID.randomUUID();

        ApiKey apiKey =
                ApiKey.builder()
                        .id(id)
                        .ownerId(ownerId)
                        .name("Test Key")
                        .keyHash("hash123")
                        .keyPrefix("bank_")
                        .expiresAt(Instant.now().plusSeconds(3600))
                        .build();

        assertEquals(id, apiKey.getId());
        assertEquals(ownerId, apiKey.getOwnerId());
        assertEquals("Test Key", apiKey.getName());
        assertFalse(apiKey.isRevoked());
    }
}
