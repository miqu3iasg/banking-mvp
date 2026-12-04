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
 * <p>Provides the locked batch query that feeds {@link OutboxProcessor}. The lock is what keeps two
 * processor instances from dispatching the same row at the same time.
 */
@Repository
public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Finds pending outbox events eligible for processing, locked for update.
     *
     * <p>Eligibility is {@code status = PENDING} and either no previous attempt or a {@code
     * lastAttemptAt} older than {@code retryBefore}. The caller passes the current instant, so
     * there is no backoff window beyond the polling interval.
     *
     * <p>{@code PESSIMISTIC_WRITE} holds a row lock until the caller's transaction ends, and the
     * batch size is capped by {@code limit} (oldest first). There is no {@code SKIP LOCKED}, so a
     * second processor instance waits on the first instance's locked rows instead of moving on to
     * the next batch.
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
