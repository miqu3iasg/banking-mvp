package com.miqu3iasg.banking.auth.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Class RefreshTokenTest. */
class RefreshTokenTest {

    @Test
    void isExpiredWhenExpiresAtInFutureReturnsFalse() {
        RefreshToken token = new RefreshToken();
        token.setExpiresAt(Instant.now().plusSeconds(3600));

        assertFalse(token.isExpired());
    }

    @Test
    void isExpiredWhenExpiresAtInPastReturnsTrue() {
        RefreshToken token = new RefreshToken();
        token.setExpiresAt(Instant.now().minusSeconds(3600));

        assertTrue(token.isExpired());
    }

    @Test
    void isValidWhenNotRevokedAndNotExpiredReturnsTrue() {
        RefreshToken token = new RefreshToken();
        token.setRevoked(false);
        token.setExpiresAt(Instant.now().plusSeconds(3600));

        assertTrue(token.isValid());
    }

    @Test
    void isValidWhenRevokedReturnsFalse() {
        RefreshToken token = new RefreshToken();
        token.setRevoked(true);
        token.setExpiresAt(Instant.now().plusSeconds(3600));

        assertFalse(token.isValid());
    }

    @Test
    void isValidWhenExpiredReturnsFalse() {
        RefreshToken token = new RefreshToken();
        token.setRevoked(false);
        token.setExpiresAt(Instant.now().minusSeconds(3600));

        assertFalse(token.isValid());
    }

    @Test
    void builderCreatesValidRefreshToken() {
        UUID id = UUID.randomUUID();

        UUID userId = UUID.randomUUID();

        UUID familyId = UUID.randomUUID();

        RefreshToken token =
                RefreshToken.builder()
                        .id(id)
                        .userId(userId)
                        .familyId(familyId)
                        .tokenHash("hash123")
                        .deviceFingerprint("test-device")
                        .expiresAt(Instant.now().plusSeconds(3600))
                        .build();

        assertEquals(id, token.getId());
        assertEquals(userId, token.getUserId());
        assertEquals(familyId, token.getFamilyId());
        assertFalse(token.isRevoked());
    }
}
