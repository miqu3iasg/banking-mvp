package com.miqu3iasg.banking.shared.audit;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service for recording audit log entries for account lifecycle events.
 *
 * <p>All write methods run in their own transaction ({@code Propagation.REQUIRES_NEW}) so audit
 * records persist independently of the caller's transaction outcome.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    /** The Entity Account. */
    private static final String ENTITY_ACCOUNT = "ACCOUNT";

    /** The Audit Log Repository. */
    private final AuditLogRepository auditLogRepository;

    /**
     * Records that an account was created.
     *
     * @param accountId the account identifier
     * @param accountNumber the account number
     * @param accountType the account type
     * @param documentSuffix the masked document suffix
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAccountCreated(
            UUID accountId, String accountNumber, String accountType, String documentSuffix) {
        String afterData =
                AccountAuditPayload.builder()
                        .accountNumber(accountNumber)
                        .type(accountType)
                        .status("ACTIVE")
                        .documentSuffix(documentSuffix)
                        .build()
                        .toJson();

        persist(
                AuditLog.of(
                        ENTITY_ACCOUNT,
                        accountId,
                        AuditAction.CREATE,
                        null,
                        "Account opened: " + accountNumber,
                        null,
                        afterData));
    }

    /**
     * Records a status change for an account.
     *
     * @param accountId the account identifier
     * @param accountNumber the account number
     * @param fromStatus the previous status
     * @param toStatus the new status
     * @param actorId the actor who initiated the change
     * @param reason the reason for the change
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordStatusChange(
            UUID accountId,
            String accountNumber,
            String fromStatus,
            String toStatus,
            UUID actorId,
            String reason) {
        String beforeData =
                AccountStatusPayload.builder()
                        .accountNumber(accountNumber)
                        .status(fromStatus)
                        .build()
                        .toJson();

        String afterData =
                AccountStatusPayload.builder()
                        .accountNumber(accountNumber)
                        .status(toStatus)
                        .reason(reason)
                        .build()
                        .toJson();

        String description = "Status changed %s → %s: %s".formatted(fromStatus, toStatus, reason);

        persist(
                AuditLog.of(
                        ENTITY_ACCOUNT,
                        accountId,
                        AuditAction.STATUS_CHANGE,
                        actorId,
                        description,
                        beforeData,
                        afterData));
    }

    private void persist(AuditLog entry) {
        auditLogRepository.save(entry);

        log.debug(
                "Audit recorded: action={}, entity={}, entityId={}",
                entry.getAction(),
                entry.getEntityType(),
                entry.getEntityId());
    }
}
