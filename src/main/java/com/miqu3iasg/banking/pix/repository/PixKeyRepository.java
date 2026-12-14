package com.miqu3iasg.banking.pix.repository;

import com.miqu3iasg.banking.pix.domain.PixKey;
import com.miqu3iasg.banking.pix.domain.PixKeyStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for {@link PixKey} rows.
 *
 * <p>All declared queries are derived. The value-based ones compare the value exactly as stored,
 * without applying {@code PixKey}'s normalisation. The partial unique index on {@code (value) WHERE
 * status = 'ACTIVE'} is the database guarantee behind the existence checks.
 */
@Repository
public interface PixKeyRepository extends JpaRepository<PixKey, UUID> {
    /**
     * Checks whether any key with the given value currently has the given status.
     *
     * <p>The comparison is exact and covers all accounts: {@code PixKeyService} uses it with {@code
     * ACTIVE} to reject a duplicate registration globally.
     *
     * @param value the key value, in its normalised form
     * @param status the status to match
     * @return {@code true} if at least one key matches both value and status
     */
    boolean existsByValueAndStatus(String value, PixKeyStatus status);

    /**
     * Returns the account's keys in the given status, in no particular order.
     *
     * <p>Used with {@code ACTIVE} to list the keys of an account.
     *
     * @param accountId the account identifier
     * @param status the status to match
     * @return the matching keys, possibly empty
     */
    List<PixKey> findByAccountIdAndStatus(UUID accountId, PixKeyStatus status);

    /**
     * Finds the key with the given value and status.
     *
     * <p>Exact match on the stored value; no production caller uses this query today.
     *
     * @param value the key value, in its normalised form
     * @param status the status to match
     * @return the matching key, or empty
     */
    Optional<PixKey> findByValueAndStatus(String value, PixKeyStatus status);

    /**
     * Returns every key in the given status, in no particular order.
     *
     * <p>{@code WebhookRegistrationService} uses it with {@code ACTIVE} to register the webhook for
     * each key.
     *
     * @param status the status to match
     * @return all keys with the given status, possibly empty
     */
    List<PixKey> findAllByStatus(PixKeyStatus status);
}
