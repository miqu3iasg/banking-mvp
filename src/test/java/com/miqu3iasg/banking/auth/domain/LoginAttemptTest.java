package com.miqu3iasg.banking.auth.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Class LoginAttemptTest. */
class LoginAttemptTest {

    @Test
    void builderCreatesValidLoginAttempt() {
        UUID id = UUID.randomUUID();

        UUID userId = UUID.randomUUID();

        LoginAttempt attempt =
                LoginAttempt.builder()
                        .id(id)
                        .userId(userId)
                        .emailHash("emailhash")
                        .ipHash("iphash")
                        .userAgentHash("uahash")
                        .success(true)
                        .build();

        assertEquals(id, attempt.getId());
        assertEquals(userId, attempt.getUserId());
        assertEquals("emailhash", attempt.getEmailHash());
        assertEquals("iphash", attempt.getIpHash());
        assertTrue(attempt.isSuccess());
    }

    @Test
    void successFlagReturnsCorrectValue() {
        LoginAttempt successAttempt = LoginAttempt.builder().success(true).build();

        LoginAttempt failureAttempt = LoginAttempt.builder().success(false).build();

        assertTrue(successAttempt.isSuccess());
        assertFalse(failureAttempt.isSuccess());
    }

    @Test
    void failureReasonReturnsCorrectValue() {
        LoginAttempt attempt =
                LoginAttempt.builder().success(false).failureReason("INVALID_PASSWORD").build();

        assertEquals("INVALID_PASSWORD", attempt.getFailureReason());
    }

    @Test
    void lockedOutFlagReturnsCorrectValue() {
        LoginAttempt lockedOut = LoginAttempt.builder().lockedOut(true).build();

        LoginAttempt notLockedOut = LoginAttempt.builder().lockedOut(false).build();

        assertTrue(lockedOut.isLockedOut());
        assertFalse(notLockedOut.isLockedOut());
    }
}
