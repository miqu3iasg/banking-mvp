package com.miqu3iasg.banking.shared.idempotency;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spring Data JPA repository for {@link IdempotencyKey} entities.
 *
 * <p>Provides key lookup by natural key, batch deletion of expired keys, and atomic claim-insertion
 * via {@code INSERT ... ON CONFLICT DO NOTHING}. The two modifying queries are native SQL and
 * declare {@code @Transactional}, so they join the caller's transaction when one exists.
 */
@Repository
public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, IdempotencyKeyId> {

    /**
     * Finds an idempotency key by its natural key without owner scoping.
     *
     * <p>Intended for diagnostics and tests; production callers must use {@link
     * #findByOwnerIdAndKey(String, String)} so another owner's key is never observed.
     *
     * @param key the idempotency key, never {@code null}
     * @return the matching key record, or empty if none exists
     */
    Optional<IdempotencyKey> findByKey(String key);

    /**
     * Finds an idempotency key by owner scope and natural key.
     *
     * @param ownerId the owning scope, never {@code null}
     * @param key the idempotency key, never {@code null}
     * @return the matching key record, or empty if none exists
     */
    Optional<IdempotencyKey> findByOwnerIdAndKey(String ownerId, String key);

    /**
     * Deletes expired idempotency keys up to the given batch size.
     *
     * <p>Rows are selected by a {@code LIMIT} subquery with no ordering, so a batch contains an
     * arbitrary set of expired rows. Callers loop until fewer than {@code batchSize} rows are
     * deleted.
     *
     * @param expiredBefore the expiration threshold
     * @param batchSize the maximum number of rows to delete
     * @return the number of rows deleted
     */
    @Modifying
    @Transactional
    @Query(
            value =
                    """
    DELETE FROM idempotency_keys
    WHERE (owner_id, idempotency_key) IN (
        SELECT owner_id, idempotency_key FROM idempotency_keys
        WHERE expires_at < :expiredBefore
        LIMIT :batchSize
    )
    """,
            nativeQuery = true)
    int deleteExpiredBefore(
            @Param("expiredBefore") Instant expiredBefore, @Param("batchSize") int batchSize);

    /**
     * Atomically inserts a PENDING idempotency key, or reclaims it when the existing row is
     * expired.
     *
     * <p>The insert leaves {@code response_body} {@code NULL} and sets {@code status = 'PENDING'};
     * an unexpired conflict does nothing, while an expired conflict is replaced with the new claim.
     * The conflict clause makes the claim atomic, so exactly one concurrent caller receives {@code
     * 1}.
     *
     * @param ownerId the owning scope
     * @param key the idempotency key
     * @param operationType the operation type
     * @param createdAt the creation timestamp
     * @param expiresAt the expiration timestamp
     * @return 1 if the key was inserted, 0 if it already existed
     */
    @Modifying
    @Transactional
    @Query(
            value =
                    """
    INSERT INTO idempotency_keys
        (owner_id, idempotency_key, operation_type, response_body, status, created_at, expires_at)
    VALUES
        (:ownerId, :key, :operationType, NULL, 'PENDING', :createdAt, :expiresAt)
    ON CONFLICT (owner_id, idempotency_key) DO UPDATE
        SET operation_type = EXCLUDED.operation_type,
            response_body = NULL,
            status = 'PENDING',
            created_at = EXCLUDED.created_at,
            expires_at = EXCLUDED.expires_at
        WHERE idempotency_keys.expires_at < EXCLUDED.created_at
    """,
            nativeQuery = true)
    int insertIfAbsent(
            @Param("ownerId") String ownerId,
            @Param("key") String key,
            @Param("operationType") String operationType,
            @Param("createdAt") Instant createdAt,
            @Param("expiresAt") Instant expiresAt);
}
