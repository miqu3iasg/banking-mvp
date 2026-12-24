package com.miqu3iasg.banking.shared.audit;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for {@link AuditLog} entries in {@code shared_audit_log}.
 *
 * <p>Not to be confused with {@code auth.repository.AuditLogRepository}, which is qualified as
 * {@code authAuditLogRepository} and manages the authentication log.
 */
@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    /**
     * Finds audit log entries for the given entity type and identifier, ordered by creation time
     * descending.
     *
     * <p>Currently unused: transaction and account audit writes only use {@code save}. The
     * generated query still relies on the {@code idx_shared_audit_entity} index.
     *
     * @param entityType the entity type
     * @param entityId the entity identifier
     * @return a list of audit log entries, newest first, possibly empty
     */
    List<AuditLog> findByEntityTypeAndEntityIdOrderByCreatedAtDesc(
            String entityType, UUID entityId);
}
