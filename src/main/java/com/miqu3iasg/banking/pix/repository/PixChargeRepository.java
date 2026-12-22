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
     * Returns one page of overdue pending charges for the expiration scheduler.
     *
     * <p>Selects rows whose status is {@code PENDING}, whose expiry instant is before {@code now}
     * and whose id is greater than {@code afterId} when supplied, ordered by id ascending. Keyset
     * paging keeps the walk correct when expired rows leave the filter between page reads; no lock
     * is taken.
     *
     * @param now the reference instant
     * @param afterId the last processed charge id, or {@code null} for the first page
     * @param pageable the requested page size
     * @return one ordered page of pending charges expired before {@code now}
     */
    @Query(
            """
SELECT c
FROM PixCharge c
WHERE c.status = com.miqu3iasg.banking.pix.domain.PixChargeStatus.PENDING
AND c.expiresAt < :now
AND (:afterId IS NULL OR c.id > :afterId)
ORDER BY c.id ASC
""")
    Page<PixCharge> findExpiredPendingCharges(
            @Param("now") Instant now, @Param("afterId") UUID afterId, Pageable pageable);
}
