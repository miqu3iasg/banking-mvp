package com.miqu3iasg.banking.auth.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Class EmailVerificationTokenTest. */
class EmailVerificationTokenTest {

    @Test
    void isExpiredWhenExpiresAtInFutureReturnsFalse() {
        EmailVerificationToken token = new EmailVerificationToken();
        token.setExpiresAt(Instant.now().plusSeconds(3600));

        assertFalse(token.isExpired());
    }

    @Test
    void isExpiredWhenExpiresAtInPastReturnsTrue() {
        EmailVerificationToken token = new EmailVerificationToken();
        token.setExpiresAt(Instant.now().minusSeconds(3600));

        assertTrue(token.isExpired());
    }

    @Test
    void isValidWhenNotConsumedAndNotExpiredReturnsTrue() {
        EmailVerificationToken token = new EmailVerificationToken();
        token.setConsumed(false);
        token.setExpiresAt(Instant.now().plusSeconds(3600));

        assertTrue(token.isValid());
    }

    @Test
    void isValidWhenConsumedReturnsFalse() {
        EmailVerificationToken token = new EmailVerificationToken();
        token.setConsumed(true);
        token.setExpiresAt(Instant.now().plusSeconds(3600));

        assertFalse(token.isValid());
    }

    @Test
    void isValidWhenExpiredReturnsFalse() {
        EmailVerificationToken token = new EmailVerificationToken();
        token.setConsumed(false);
        token.setExpiresAt(Instant.now().minusSeconds(3600));

        assertFalse(token.isValid());
    }

    @Test
    void consumeSetsConsumedFlagAndTimestamp() {
        EmailVerificationToken token = new EmailVerificationToken();

        Instant beforeConsume = Instant.now();

        token.consume();

        assertTrue(token.isConsumed());
        assertNotNull(token.getConsumedAt());
        assertTrue(token.getConsumedAt().isAfter(beforeConsume.minusSeconds(1)));
        assertTrue(token.getConsumedAt().isBefore(Instant.now().plusSeconds(1)));
    }

    @Test
    void incrementResendCountIncrementsCounter() {
        EmailVerificationToken token = new EmailVerificationToken();
        token.setResendCount(0);

        token.incrementResendCount();

        assertEquals(1, token.getResendCount());
        assertNotNull(token.getLastResentAt());
    }

    @Test
    void builderCreatesValidToken() {
        UUID id = UUID.randomUUID();

        UUID userId = UUID.randomUUID();

        EmailVerificationToken token =
                EmailVerificationToken.builder()
                        .id(id)
                        .userId(userId)
                        .tokenHash("hash123")
                        .emailHash("emailhash")
                        .expiresAt(Instant.now().plusSeconds(3600))
                        .build();

        assertEquals(id, token.getId());
        assertEquals(userId, token.getUserId());
        assertFalse(token.isConsumed());
    }
}
