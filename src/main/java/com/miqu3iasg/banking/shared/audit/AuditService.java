package com.miqu3iasg.banking.shared.audit;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records account lifecycle audit entries in {@code shared_audit_log}.
 *
 * <p>Each write method is annotated {@code Propagation.REQUIRES_NEW} and is a public method on a
 * Spring bean, so the annotation applies: the audit row commits or rolls back independently of the
 * caller's transaction, so it survives a later rollback of the business operation. An exception
 * from an audit write still propagates to the caller, and the caller decides whether to swallow it.
 *
 * <p>Currently unused — {@code recordAccountCreated} and {@code recordStatusChange} have no
 * callers; account audit is not wired into the account service. Transaction audit goes through
 * {@code TransactionAuditService} instead.
 *
 * <p>The {@code description} column is limited to 500 characters; long account numbers or reasons
 * are not truncated here, so an over-long description fails at the database boundary.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    /** Value stored in {@code entity_type} for every entry written by this service. */
    private static final String ENTITY_ACCOUNT = "ACCOUNT";

    /** Target of every write; see {@link AuditLogRepository}. */
    private final AuditLogRepository auditLogRepository;

    /**
     * Records that an account was created.
     *
     * <p>Writes {@code CREATE} with no actor and no before snapshot; the after snapshot always
     * records the status as {@code ACTIVE}, regardless of the account's eventual state.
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
     * <p>Writes {@code STATUS_CHANGE} with a before snapshot holding the old status and an after
     * snapshot holding the new status plus the reason. The reason appears only in the after
     * snapshot.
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

    /**
     * Saves the entry and logs its identity at debug level.
     *
     * <p>Runs inside the caller's {@code REQUIRES_NEW} transaction, so a save failure propagates to
     * the caller and no partial entry is committed.
     *
     * @param entry the entry to persist
     */
    private void persist(AuditLog entry) {
        auditLogRepository.save(entry);

        log.debug(
                "Audit recorded: action={}, entity={}, entityId={}",
                entry.getAction(),
                entry.getEntityType(),
                entry.getEntityId());
    }
}
