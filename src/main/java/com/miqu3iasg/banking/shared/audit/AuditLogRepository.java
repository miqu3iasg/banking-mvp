package com.miqu3iasg.banking.shared.audit;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Spring Data JPA repository for {@link AuditLog} entities. */
@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    /**
     * Finds audit log entries for the given entity type and identifier, ordered by creation time
     * descending.
     *
     * @param entityType the entity type
     * @param entityId the entity identifier
     * @return a list of audit log entries
     */
    List<AuditLog> findByEntityTypeAndEntityIdOrderByCreatedAtDesc(
            String entityType, UUID entityId);
}
