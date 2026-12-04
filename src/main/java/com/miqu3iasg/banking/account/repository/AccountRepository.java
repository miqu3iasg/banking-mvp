package com.miqu3iasg.banking.account.repository;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.domain.AccountStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for {@link Account} entities.
 *
 * <p>Provides lookups by account number and document number, account number generation, and locked
 * reads for both concurrency strategies. The pessimistic read is the one used by the transfer path
 * (ADR-003); the optimistic read is used by the account status-transition retry loop.
 */
@Repository
public interface AccountRepository extends JpaRepository<Account, UUID> {

    /**
     * Finds an account by its account number.
     *
     * <p>Not used by production code; kept for lookups and tests.
     *
     * @param accountNumber the account number
     * @return the matching account, or empty
     */
    Optional<Account> findByAccountNumber(String accountNumber);

    /**
     * Checks whether an account exists for the given document number.
     *
     * @param documentNumber the document number
     * @return {@code true} if an account exists
     */
    boolean existsByDocumentNumber(String documentNumber);

    /**
     * Checks whether an account exists for the given account number.
     *
     * @param accountNumber the account number
     * @return {@code true} if an account exists
     */
    boolean existsByAccountNumber(String accountNumber);

    /**
     * Generates the next account number from the database sequence.
     *
     * <p>Uses the native sequence {@code account_number_seq} and left-pads to eight digits.
     * Sequence values are not transactional, so a rolled-back insert still consumes a number;
     * uniqueness is still guaranteed by the sequence, and the unique index backs it up.
     *
     * @return a zero-padded 8-digit account number string
     */
    @Query(value = "SELECT LPAD(nextval('account_number_seq')::text, 8, '0')", nativeQuery = true)
    String generateAccountNumber();

    /**
     * Finds an account by ID with an optimistic lock.
     *
     * <p>{@code OPTIMISTIC} checks the {@code version} at flush time; it does not block other
     * readers. The 2000 ms hint is advisory and depends on the database. Used by {@code
     * AccountStateTransitions} inside its per-attempt transaction.
     *
     * @param id the account identifier
     * @return the matching account, or empty
     */
    @Lock(LockModeType.OPTIMISTIC)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "2000"))
    @Query("SELECT a FROM Account a WHERE a.id = :id")
    Optional<Account> findByIdWithOptimisticLock(@Param("id") UUID id);

    /**
     * Finds an account by ID with a pessimistic write lock.
     *
     * <p>{@code PESSIMISTIC_WRITE} issues {@code SELECT ... FOR UPDATE}, blocking other writers
     * until the transaction ends. Used by the transfer path, which locks the two accounts in
     * ascending UUID order to avoid deadlock (ADR-003).
     *
     * @param id the account identifier
     * @return the matching account, or empty
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "2000"))
    @Query("SELECT a FROM Account a WHERE a.id = :id")
    Optional<Account> findByIdWithPessimisticLock(@Param("id") UUID id);

    /**
     * Counts accounts by status.
     *
     * @param status the account status
     * @return the count of accounts with the given status
     */
    @Query("SELECT COUNT(a) FROM Account a WHERE a.status = :status")
    long countByStatus(@Param("status") AccountStatus status);

    /**
     * Counts active accounts.
     *
     * <p>Only used by tests; no production metric is registered from it.
     *
     * @return the number of ACTIVE accounts
     */
    default long countActiveAccounts() {
        return countByStatus(AccountStatus.ACTIVE);
    }
}
