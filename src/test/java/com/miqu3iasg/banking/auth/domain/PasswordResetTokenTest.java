package com.miqu3iasg.banking.auth.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Class PasswordResetTokenTest. */
class PasswordResetTokenTest {

    @Test
    void isExpiredWhenExpiresAtInFutureReturnsFalse() {
        PasswordResetToken token = new PasswordResetToken();
        token.setExpiresAt(Instant.now().plusSeconds(3600));

        assertFalse(token.isExpired());
    }

    @Test
    void isExpiredWhenExpiresAtInPastReturnsTrue() {
        PasswordResetToken token = new PasswordResetToken();
        token.setExpiresAt(Instant.now().minusSeconds(3600));

        assertTrue(token.isExpired());
    }

    @Test
    void isValidWhenNotConsumedAndNotExpiredReturnsTrue() {
        PasswordResetToken token = new PasswordResetToken();
        token.setConsumed(false);
        token.setExpiresAt(Instant.now().plusSeconds(3600));

        assertTrue(token.isValid());
    }

    @Test
    void isValidWhenConsumedReturnsFalse() {
        PasswordResetToken token = new PasswordResetToken();
        token.setConsumed(true);
        token.setExpiresAt(Instant.now().plusSeconds(3600));

        assertFalse(token.isValid());
    }

    @Test
    void isValidWhenExpiredReturnsFalse() {
        PasswordResetToken token = new PasswordResetToken();
        token.setConsumed(false);
        token.setExpiresAt(Instant.now().minusSeconds(3600));

        assertFalse(token.isValid());
    }

    @Test
    void consumeSetsConsumedFlagAndTimestamp() {
        PasswordResetToken token = new PasswordResetToken();

        Instant beforeConsume = Instant.now();

        token.consume();

        assertTrue(token.isConsumed());
        assertNotNull(token.getConsumedAt());
        assertTrue(token.getConsumedAt().isAfter(beforeConsume.minusSeconds(1)));
        assertTrue(token.getConsumedAt().isBefore(Instant.now().plusSeconds(1)));
    }

    @Test
    void incrementAttemptIncreasesCounter() {
        PasswordResetToken token = new PasswordResetToken();
        token.setAttemptCount(0);

        token.incrementAttempt();

        assertEquals(1, token.getAttemptCount());
    }

    @Test
    void incrementAttemptWhenMultipleAttemptsIncrementsCorrectly() {
        PasswordResetToken token = new PasswordResetToken();
        token.setAttemptCount(0);

        token.incrementAttempt();
        token.incrementAttempt();
        token.incrementAttempt();

        assertEquals(3, token.getAttemptCount());
    }

    @Test
    void builderCreatesValidToken() {
        UUID id = UUID.randomUUID();

        UUID userId = UUID.randomUUID();

        PasswordResetToken token =
                PasswordResetToken.builder()
                        .id(id)
                        .userId(userId)
                        .tokenHash("hash123")
                        .expiresAt(Instant.now().plusSeconds(3600))
                        .build();

        assertEquals(id, token.getId());
        assertEquals(userId, token.getUserId());
        assertFalse(token.isConsumed());
    }
}
