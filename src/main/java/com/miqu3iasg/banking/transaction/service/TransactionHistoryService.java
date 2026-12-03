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
 * Service for querying transaction history.
 *
 * <p>All operations are read-only and run within a {@code @Transactional(readOnly = true)}
 * transaction. Access is scoped to accounts owned by the authenticated user.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TransactionHistoryService {

    /** The Transaction Repository. */
    private final TransactionRepository transactionRepository;

    /** The Account Repository. */
    private final AccountRepository accountRepository;

    /**
     * Finds transactions for the given account within an optional date range and type filter,
     * paginated according to the supplied pageable.
     *
     * @param accountId the account identifier, never {@code null}
     * @param userId the authenticated user identifier, never {@code null}
     * @param from the start of the date range (inclusive), or {@code null}
     * @param to the end of the date range (inclusive), or {@code null}
     * @param type the transaction type filter, or {@code null}
     * @param pageable the pagination and sorting specification, never {@code null}
     * @return a page of {@link TransactionResponse} entries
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
