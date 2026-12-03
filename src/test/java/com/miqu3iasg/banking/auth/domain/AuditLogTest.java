package com.miqu3iasg.banking.auth.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Class AuditLogTest. */
class AuditLogTest {

    @Test
    void builderCreatesValidAuditLog() {
        UUID id = UUID.randomUUID();

        UUID userId = UUID.randomUUID();

        AuditLog log =
                AuditLog.builder()
                        .id(id)
                        .userId(userId)
                        .eventType("LOGIN_SUCCESS")
                        .outcome("SUCCESS")
                        .ipHash("iphash123")
                        .userAgentHash("uahash123")
                        .traceId(UUID.randomUUID().toString())
                        .build();

        assertEquals(id, log.getId());
        assertEquals(userId, log.getUserId());
        assertEquals("LOGIN_SUCCESS", log.getEventType());
        assertEquals("SUCCESS", log.getOutcome());
    }

    @Test
    void eventTypeReturnsCorrectValue() {
        AuditLog log = AuditLog.builder().eventType("PASSWORD_CHANGE").build();
        assertEquals("PASSWORD_CHANGE", log.getEventType());
    }

    @Test
    void outcomeReturnsCorrectValue() {
        AuditLog log = AuditLog.builder().outcome("FAILURE").build();
        assertEquals("FAILURE", log.getOutcome());
    }

    @Test
    void traceIdReturnsCorrectValue() {
        String traceId = UUID.randomUUID().toString();

        AuditLog log = AuditLog.builder().traceId(traceId).build();
        assertEquals(traceId, log.getTraceId());
    }
}
