package com.miqu3iasg.banking.transaction.service;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.shared.exception.AccountNotFoundException;
import com.miqu3iasg.banking.transaction.api.dto.TransactionResponse;
import com.miqu3iasg.banking.transaction.domain.Transaction;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import com.miqu3iasg.banking.transaction.repository.TransactionRepository;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service for querying the statement of one account.
 *
 * <p>The single method runs in a {@code @Transactional(readOnly = true)} transaction. Access is
 * scoped to the account creator: a missing account and an account owned by somebody else both fail
 * with {@link AccountNotFoundException}, so the endpoint does not disclose that an ID exists.
 *
 * <p>The ownership filter is written inline instead of using {@code Account.isOwnedBy}. The date
 * range is not validated: an inverted range is passed to the repository and yields an empty page,
 * not an error.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TransactionHistoryService {

    /** Source of the statement rows. */
    private final TransactionRepository transactionRepository;

    /** Used only to verify that the caller owns the account. */
    private final AccountRepository accountRepository;

    /**
     * Finds transactions for the given account within an optional date range and type filter,
     * paginated according to the supplied pageable.
     *
     * <p>The account lookup uses the plain {@code findById}, without a lock, because the
     * transaction is read-only. The filters are applied by the repository: {@code null} means "no
     * bound" or "all types". Sorting comes from {@code pageable} unchanged; the service sets no
     * default order.
     *
     * @param accountId the account identifier, never {@code null}
     * @param userId the authenticated user identifier, never {@code null}
     * @param from the start of the date range (inclusive), or {@code null}
     * @param to the end of the date range (inclusive), or {@code null}
     * @param type the transaction type filter, or {@code null}
     * @param pageable the pagination and sorting specification, never {@code null}
     * @return a page of {@link TransactionResponse} entries mapped from the entities
     * @throws AccountNotFoundException if the account does not exist or is not owned by the user
     */
    @Transactional(readOnly = true)
    public Page<TransactionResponse> findTransactions(
            UUID accountId,
            UUID userId,
            Instant from,
            Instant to,
            TransactionType type,
            Pageable pageable) {
        Account account =
                accountRepository
                        .findById(accountId)
                        .filter(a -> a.getCreatedBy() != null && a.getCreatedBy().equals(userId))
                        .orElseThrow(() -> new AccountNotFoundException(accountId));

        log.debug(
                "Fetching transaction history for accountId={} from={} to={} type={}",
                accountId,
                from,
                to,
                type);

        Page<Transaction> page =
                transactionRepository.findStatement(accountId, from, to, type, pageable);

        return page.map(TransactionResponse::from);
    }
}
