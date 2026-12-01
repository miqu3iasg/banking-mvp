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
 * Spring Data JPA repository for {@link Transaction} entities.
 *
 * <p>Provides lookups by idempotency key and account ID, plus a paginated statement query via
 * {@link StatementSpec}.
 */
@Repository
public interface TransactionRepository
        extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

    /**
     * Finds a transaction by its idempotency key.
     *
     * @param idempotencyKey the idempotency key
     * @return the matching transaction, or empty
     */
    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    /**
     * Finds all transactions for the given account.
     *
     * @param accountId the account identifier
     * @return a list of transactions
     */
    List<Transaction> findByAccountId(UUID accountId);

    /**
     * Finds a paginated statement for the given account with optional filters.
     *
     * @param accountId the account identifier
     * @param from the start of the date range (inclusive), or {@code null}
     * @param to the end of the date range (inclusive), or {@code null}
     * @param type the transaction type filter, or {@code null}
     * @param pageable the pagination and sorting specification
     * @return a page of transactions
     */
    default Page<Transaction> findStatement(
            UUID accountId, Instant from, Instant to, TransactionType type, Pageable pageable) {
        return findAll(StatementSpec.build(accountId, from, to, type), pageable);
    }
}
