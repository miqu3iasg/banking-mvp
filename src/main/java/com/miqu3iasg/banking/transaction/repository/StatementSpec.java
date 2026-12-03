package com.miqu3iasg.banking.transaction.repository;

import com.miqu3iasg.banking.transaction.domain.Transaction;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Specification builder for transaction statement queries.
 *
 * <p>Provides filters for account ID, date range, and transaction type. This class is not meant to
 * be instantiated.
 */
public final class StatementSpec {

    private StatementSpec() {}

    /**
     * Builds a specification for statement queries.
     *
     * @param accountId the account identifier, never {@code null}
     * @param from the start of the date range (inclusive), or {@code null}
     * @param to the end of the date range (inclusive), or {@code null}
     * @param type the transaction type filter, or {@code null}
     * @return a {@link Specification} combining all non-null filters
     */
    public static Specification<Transaction> build(
            UUID accountId, Instant from, Instant to, TransactionType type) {
        return Specification.where(accountIdEquals(accountId))
                .and(createdAfter(from))
                .and(createdBefore(to))
                .and(typeEquals(type));
    }

    private static Specification<Transaction> accountIdEquals(UUID accountId) {
        return (root, query, cb) -> cb.equal(root.get("accountId"), accountId);
    }

    private static Specification<Transaction> createdAfter(Instant from) {
        return (root, query, cb) ->
                from == null ? null : cb.greaterThanOrEqualTo(root.get("createdAt"), from);
    }

    private static Specification<Transaction> createdBefore(Instant to) {
        return (root, query, cb) ->
                to == null ? null : cb.lessThanOrEqualTo(root.get("createdAt"), to);
    }

    private static Specification<Transaction> typeEquals(TransactionType type) {
        return (root, query, cb) -> type == null ? null : cb.equal(root.get("type"), type);
    }
}
