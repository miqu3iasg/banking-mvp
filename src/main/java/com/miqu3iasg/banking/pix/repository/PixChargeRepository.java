package com.miqu3iasg.banking.pix.repository;

import com.miqu3iasg.banking.pix.domain.PixCharge;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for {@link PixCharge} rows.
 *
 * <p>Besides the inherited CRUD operations it provides the lookups used by the PIX service and the
 * expiration scheduler, plus an account listing used by integration tests.
 */
@Repository
public interface PixChargeRepository extends JpaRepository<PixCharge, UUID> {
    Optional<PixCharge> findByTxid(String txid);

    boolean existsByTxid(String txid);

    /**
     * Returns every charge of one account, newest first by creation instant.
     *
     * <p>Unbounded and unpaged; only integration tests use it to assert persisted charges.
     *
     * @param accountId the account identifier
     * @return the account's charges in descending creation order, possibly empty
     */
    @Query("SELECT c FROM PixCharge c WHERE c.accountId = :accountId ORDER BY c.createdAt DESC")
    java.util.List<PixCharge> findByAccountIdOrderByCreatedAtDesc(
            @Param("accountId") UUID accountId);

    /**
     * Returns all overdue pending charges in a single list.
     *
     * <p>Selects rows whose status is {@code PENDING} and whose expiry instant is before {@code
     * now}. The query has no ordering, no locking and no limit; no production caller uses this
     * overload — the expiration scheduler uses the paginated one to avoid loading every row at
     * once.
     *
     * @param now the reference instant
     * @return every pending charge expired before {@code now}, possibly empty
     */
    @Query(
            """
SELECT c
FROM PixCharge c
WHERE c.status = com.miqu3iasg.banking.pix.domain.PixChargeStatus.PENDING
AND c.expiresAt < :now
""")
    List<PixCharge> findExpiredPendingCharges(@Param("now") Instant now);

    /**
     * Returns one page of overdue pending charges for the expiration scheduler.
     *
     * <p>Same filter as the unpaginated overload — status {@code PENDING} and expiry instant before
     * {@code now} — with no explicit ordering and no lock; the caller supplies paging. The
     * scheduler walks the pages while expiring each row, so rows leave the filter between page
     * reads.
     *
     * @param now the reference instant
     * @param pageable the requested page and size
     * @return one page of pending charges expired before {@code now}
     */
    @Query(
            """
SELECT c
FROM PixCharge c
WHERE c.status = com.miqu3iasg.banking.pix.domain.PixChargeStatus.PENDING
AND c.expiresAt < :now
""")
    Page<PixCharge> findExpiredPendingCharges(@Param("now") Instant now, Pageable pageable);
}
