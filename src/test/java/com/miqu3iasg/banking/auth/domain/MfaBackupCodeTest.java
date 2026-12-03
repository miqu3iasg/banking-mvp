package com.miqu3iasg.banking.auth.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Class MfaBackupCodeTest. */
class MfaBackupCodeTest {

    @Test
    void markUsedSetsUsedFlagAndTimestamp() {
        MfaBackupCode backupCode = new MfaBackupCode();

        Instant beforeMark = Instant.now();

        backupCode.markUsed();

        assertTrue(backupCode.isUsed());
        assertNotNull(backupCode.getUsedAt());
        assertTrue(backupCode.getUsedAt().isAfter(beforeMark.minusSeconds(1)));
        assertTrue(backupCode.getUsedAt().isBefore(Instant.now().plusSeconds(1)));
    }

    @Test
    void builderCreatesValidBackupCode() {
        UUID id = UUID.randomUUID();

        UUID userId = UUID.randomUUID();

        MfaBackupCode backupCode =
                MfaBackupCode.builder().id(id).userId(userId).codeHash("codehash123").build();

        assertEquals(id, backupCode.getId());
        assertEquals(userId, backupCode.getUserId());
        assertEquals("codehash123", backupCode.getCodeHash());
        assertFalse(backupCode.isUsed());
    }

    @Test
    void codeHashReturnsCorrectValue() {
        MfaBackupCode backupCode = MfaBackupCode.builder().codeHash("test_hash_value").build();

        assertEquals("test_hash_value", backupCode.getCodeHash());
    }
}
