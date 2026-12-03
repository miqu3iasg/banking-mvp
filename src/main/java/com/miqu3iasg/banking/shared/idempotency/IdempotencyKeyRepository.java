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
 * via {@code INSERT ... ON CONFLICT DO NOTHING}.
 */
@Repository
public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, String> {

    /**
     * Finds an idempotency key by its natural key.
     *
     * @param key the idempotency key, never {@code null}
     * @return the matching key record, or empty if none exists
     */
    Optional<IdempotencyKey> findByKey(String key);

    /**
     * Deletes expired idempotency keys up to the given batch size.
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
    WHERE idempotency_key IN (
        SELECT idempotency_key FROM idempotency_keys
        WHERE expires_at < :expiredBefore
        LIMIT :batchSize
    )
    """,
            nativeQuery = true)
    int deleteExpiredBefore(
            @Param("expiredBefore") Instant expiredBefore, @Param("batchSize") int batchSize);

    /**
     * Atomically inserts a PENDING idempotency key, doing nothing if the key already exists.
     * Returns 1 if inserted, 0 if a conflict occurred.
     *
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
        (idempotency_key, operation_type, response_body, status, created_at, expires_at)
    VALUES
        (:key, :operationType, NULL, 'PENDING', :createdAt, :expiresAt)
    ON CONFLICT (idempotency_key) DO NOTHING
    """,
            nativeQuery = true)
    int insertIfAbsent(
            @Param("key") String key,
            @Param("operationType") String operationType,
            @Param("createdAt") Instant createdAt,
            @Param("expiresAt") Instant expiresAt);
}
