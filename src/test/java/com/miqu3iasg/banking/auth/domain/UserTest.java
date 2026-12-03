package com.miqu3iasg.banking.auth.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Class UserTest. */
class UserTest {

    @Test
    void isLockedWhenLockedUntilInFutureReturnsTrue() {
        User user = new User();
        user.setLockedUntil(Instant.now().plusSeconds(3600));

        assertTrue(user.isLocked());
    }

    @Test
    void isLockedWhenLockedUntilInPastReturnsFalse() {
        User user = new User();
        user.setLockedUntil(Instant.now().minusSeconds(3600));

        assertFalse(user.isLocked());
    }

    @Test
    void isLockedWhenLockedUntilIsNullReturnsFalse() {
        User user = new User();

        assertFalse(user.isLocked());
    }

    @Test
    void isPasswordExpiredWhenExpiresAtInFutureReturnsFalse() {
        User user = new User();
        user.setPasswordExpiresAt(Instant.now().plusSeconds(3600));

        assertFalse(user.isPasswordExpired());
    }

    @Test
    void isPasswordExpiredWhenExpiresAtInPastReturnsTrue() {
        User user = new User();
        user.setPasswordExpiresAt(Instant.now().minusSeconds(3600));

        assertTrue(user.isPasswordExpired());
    }

    @Test
    void isPasswordExpiredWhenExpiresAtIsNullReturnsFalse() {
        User user = new User();

        assertFalse(user.isPasswordExpired());
    }

    @Test
    void incrementFailedAttemptsIncrementsCounter() {
        User user = new User();
        user.setFailedLoginAttempts(0);

        user.incrementFailedAttempts();

        assertEquals(1, user.getFailedLoginAttempts());
    }

    @Test
    void resetFailedAttemptsResetsCounterToZero() {
        User user = new User();
        user.setFailedLoginAttempts(5);
        user.setLockedUntil(Instant.now().plusSeconds(3600));

        user.resetFailedAttempts();

        assertEquals(0, user.getFailedLoginAttempts());
        assertNull(user.getLockedUntil());
    }

    @Test
    void lockSetsLockedUntilTimestamp() {
        User user = new User();

        Instant lockedUntil = Instant.now().plusSeconds(3600);

        user.lock(lockedUntil);

        assertEquals(lockedUntil, user.getLockedUntil());
    }

    @Test
    void unlockClearsLockedUntilTimestamp() {
        User user = new User();
        user.setLockedUntil(Instant.now().plusSeconds(3600));
        user.setFailedLoginAttempts(5);

        user.unlock();

        assertNull(user.getLockedUntil());
        assertEquals(0, user.getFailedLoginAttempts());
    }

    @Test
    void builderCreatesValidUser() {
        UUID id = UUID.randomUUID();

        String email = "test@example.com";

        String emailHash = "hash123";

        User user =
                User.builder()
                        .id(id)
                        .email(email)
                        .emailHash(emailHash)
                        .status(AccountStatus.ACTIVE)
                        .emailVerified(true)
                        .build();

        assertEquals(id, user.getId());
        assertEquals(email, user.getEmail());
        assertEquals(emailHash, user.getEmailHash());
        assertEquals(AccountStatus.ACTIVE, user.getStatus());
        assertTrue(user.isEmailVerified());
    }
}
