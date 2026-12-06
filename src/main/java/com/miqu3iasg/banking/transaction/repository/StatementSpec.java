package com.miqu3iasg.banking.transaction.repository;

import com.miqu3iasg.banking.transaction.domain.Transaction;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Builds the {@link Specification} behind an account statement query.
 *
 * <p>The account id is mandatory; the other filters are ANDed only when non-null. Date bounds are
 * inclusive, so {@code from == to} matches rows created at exactly that instant. Nothing validates
 * the range: when {@code from} is after {@code to} the combination matches no row and the caller
 * gets an empty page.
 *
 * <p>The specification does not sort. Ordering comes exclusively from the {@code Pageable} passed
 * to {@code TransactionRepository.findStatement}.
 */
public final class StatementSpec {

    /** Utility class; never instantiated. */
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

    /**
     * Matches rows whose {@code accountId} equals the given id.
     *
     * @param accountId the account identifier
     * @return an equality predicate
     */
    private static Specification<Transaction> accountIdEquals(UUID accountId) {
        return (root, query, cb) -> cb.equal(root.get("accountId"), accountId);
    }

    /**
     * Matches rows created at or after {@code from}.
     *
     * @param from the inclusive lower bound, or {@code null} for no bound
     * @return the predicate, or one that returns {@code null} when the bound is absent
     */
    private static Specification<Transaction> createdAfter(Instant from) {
        return (root, query, cb) ->
                from == null ? null : cb.greaterThanOrEqualTo(root.get("createdAt"), from);
    }

    /**
     * Matches rows created at or before {@code to}.
     *
     * @param to the inclusive upper bound, or {@code null} for no bound
     * @return the predicate, or one that returns {@code null} when the bound is absent
     */
    private static Specification<Transaction> createdBefore(Instant to) {
        return (root, query, cb) ->
                to == null ? null : cb.lessThanOrEqualTo(root.get("createdAt"), to);
    }

    /**
     * Matches rows of the given type.
     *
     * @param type the type to match, or {@code null} for all types
     * @return the predicate, or one that returns {@code null} when the type is absent
     */
    private static Specification<Transaction> typeEquals(TransactionType type) {
        return (root, query, cb) -> type == null ? null : cb.equal(root.get("type"), type);
    }
}
