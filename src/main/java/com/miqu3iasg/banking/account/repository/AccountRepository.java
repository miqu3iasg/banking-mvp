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
 * reads for optimistic and pessimistic concurrency control.
 */
@Repository
public interface AccountRepository extends JpaRepository<Account, UUID> {

    /**
     * Finds an account by its account number.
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
     * @return a zero-padded 8-digit account number string
     */
    @Query(value = "SELECT LPAD(nextval('account_number_seq')::text, 8, '0')", nativeQuery = true)
    String generateAccountNumber();

    /**
     * Finds an account by ID with optimistic lock.
     *
     * @param id the account identifier
     * @return the matching account, or empty
     */
    @Lock(LockModeType.OPTIMISTIC)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "2000"))
    @Query("SELECT a FROM Account a WHERE a.id = :id")
    Optional<Account> findByIdWithOptimisticLock(@Param("id") UUID id);

    /**
     * Finds an account by ID with pessimistic write lock.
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
     * @return the number of ACTIVE accounts
     */
    default long countActiveAccounts() {
        return countByStatus(AccountStatus.ACTIVE);
    }
}
