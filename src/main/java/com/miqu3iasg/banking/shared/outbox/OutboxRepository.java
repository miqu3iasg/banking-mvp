package com.miqu3iasg.banking.shared.outbox;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for {@link OutboxEvent} entities.
 *
 * <p>Provides pessimistic-locked queries for fetching pending events eligible for processing.
 */
@Repository
public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Finds pending outbox events eligible for processing, locked for update.
     *
     * @param retryBefore the retry threshold instant
     * @param limit the maximum number of events to return
     * @return a list of pending outbox events, ordered by creation time
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
    SELECT e FROM OutboxEvent e
    WHERE e.status = 'PENDING'
      AND (e.lastAttemptAt IS NULL OR e.lastAttemptAt < :retryBefore)
    ORDER BY e.createdAt ASC
    LIMIT :limit
    """)
    List<OutboxEvent> findPendingForProcessing(
            @Param("retryBefore") Instant retryBefore, @Param("limit") int limit);
}
