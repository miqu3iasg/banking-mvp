package com.miqu3iasg.banking.transaction.repository;

import com.miqu3iasg.banking.transaction.domain.Transaction;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for {@link Transaction} ledger rows.
 *
 * <p>The service layer only writes through {@code save} and reads through {@link #findStatement};
 * the two derived queries below are used by integration-test support to assert persisted rows, not
 * by production paths.
 */
@Repository
public interface TransactionRepository
        extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

    /**
     * Finds the row carrying the given idempotency key.
     *
     * <p>Both transfer legs share a key, so the result is only unique for single-account rows; the
     * underlying query has no ordering and no type filter. Not used by production code.
     *
     * @param idempotencyKey the request key
     * @return one matching transaction, or empty
     */
    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    /**
     * Finds every row of one account, in whatever order the database returns them.
     *
     * <p>Used by integration tests to assert ledger contents; production statements go through
     * {@link #findStatement}. Unbounded, so it must not be called for a user-facing list.
     *
     * @param accountId the account identifier
     * @return all rows of the account, possibly empty
     */
    List<Transaction> findByAccountId(UUID accountId);

    /**
     * Finds a paginated statement for the given account with optional filters.
     *
     * <p>Delegates to {@code JpaSpecificationExecutor.findAll} with {@link StatementSpec}; the
     * {@code pageable} supplies both paging and the only ordering. Filters are inclusive and skip
     * {@code null} values, and an inverted date range simply matches nothing.
     *
     * @param accountId the account identifier, never {@code null}
     * @param from the inclusive lower date bound, or {@code null}
     * @param to the inclusive upper date bound, or {@code null}
     * @param type the transaction type filter, or {@code null}
     * @param pageable the pagination and sorting specification, never {@code null}
     * @return one page of matching transactions
     */
    default Page<Transaction> findStatement(
            UUID accountId, Instant from, Instant to, TransactionType type, Pageable pageable) {
        return findAll(StatementSpec.build(accountId, from, to, type), pageable);
    }
}
