package com.miqu3iasg.banking.transaction.service;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.shared.domain.Money;
import com.miqu3iasg.banking.shared.exception.AccountNotFoundException;
import com.miqu3iasg.banking.shared.idempotency.IdempotentOperationExecutor;
import com.miqu3iasg.banking.transaction.api.dto.TransactionResponse;
import com.miqu3iasg.banking.transaction.api.dto.TransferRequest;
import com.miqu3iasg.banking.transaction.domain.Transaction;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import com.miqu3iasg.banking.transaction.exception.SameAccountTransferException;
import com.miqu3iasg.banking.transaction.repository.TransactionRepository;
import io.micrometer.observation.annotation.Observed;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Moves funds between two accounts in one atomic transaction.
 *
 * <p>Both rows are locked with {@code PESSIMISTIC_WRITE} before any validation or mutation, in
 * ascending UUID order ({@code loadAndLockAccounts}), so two transfers over the same pair cannot
 * deadlock on each other. This is the locking rule of ADR-003 and must not be reordered. The locks
 * are held until the transaction commits.
 *
 * <p>The whole attempt runs inside a {@link RetryTemplate} that retries optimistic-lock and
 * transient data-access failures, traversing causes; a lock timeout or deadlock raised by the
 * database matches that set. The default budget is three attempts with exponential backoff and
 * jitter ({@code banking.retry.max-attempts}); each attempt opens a new transaction, so a failed
 * attempt writes no ledger row and moves no balance. Exhaustion surfaces as {@code 500
 * INTERNAL_ERROR} with the last exception unchanged.
 *
 * <p>Different from deposits and withdrawals, only the <em>origin</em> account is
 * ownership-checked. The destination may belong to another user; a test pins that behaviour. A
 * self-transfer passes the ownership check and is rejected before any balance mutation with {@code
 * SameAccountTransferException} ({@code 400}), rolling the whole attempt back.
 *
 * <p>Success writes two rows, {@code TRANSFER_DEBIT} and {@code TRANSFER_CREDIT}, sharing one
 * {@code referenceId}, and returns the debit leg. Both completion events are scheduled for after
 * commit, debit first. Idempotency is coordinated by {@link IdempotentOperationExecutor}; the key
 * alone is unique, so a replay always returns the first response.
 */
@Slf4j
@Service
public class TransferService {

    /** Operation label stored in {@code idempotency_keys.operation_type} and used in logs. */
    private static final String OPERATION_TRANSFER = OperationType.TRANSFER.name();

    /** Loads both rows, with and without a pessimistic lock. */
    private final AccountRepository accountRepository;

    /** Persists the two ledger rows. */
    private final TransactionRepository transactionRepository;

    /** Timer, amount summary and error counters for this operation. */
    private final TransactionMetrics metrics;

    /** Schedules both completion events to fire after the transaction commits. */
    private final TransactionEventPublisher transactionEventPublisher;

    /** Cache-hit, claim and response-cache coordinator for the idempotency key. */
    private final IdempotentOperationExecutor idempotentOperationExecutor;

    /** Retries lock and transient data-access failures of one attempt. */
    private final RetryTemplate retryTemplate;

    /** Opens one transaction per retry attempt and holds the pessimistic locks. */
    private final TransactionTemplate transactionTemplate;

    /**
     * Constructs a TransferService.
     *
     * @param accountRepositoryValue the account repository
     * @param transactionRepositoryValue the transaction repository
     * @param metricsValue the transaction metrics sink
     * @param transactionEventPublisherValue the post-commit event publisher
     * @param idempotentOperationExecutorValue the idempotency coordinator
     * @param retryTemplateValue the transfer-specific lock retry template, named {@code
     *     transferLockRetryTemplate}
     * @param transactionTemplateValue the transaction template that holds the locks
     */
    public TransferService(
            AccountRepository accountRepositoryValue,
            TransactionRepository transactionRepositoryValue,
            TransactionMetrics metricsValue,
            TransactionEventPublisher transactionEventPublisherValue,
            IdempotentOperationExecutor idempotentOperationExecutorValue,
            @Qualifier("transferLockRetryTemplate") RetryTemplate retryTemplateValue,
            TransactionTemplate transactionTemplateValue) {
        this.accountRepository = accountRepositoryValue;
        this.transactionRepository = transactionRepositoryValue;
        this.metrics = metricsValue;
        this.transactionEventPublisher = transactionEventPublisherValue;
        this.idempotentOperationExecutor = idempotentOperationExecutorValue;
        this.retryTemplate = retryTemplateValue;
        this.transactionTemplate = transactionTemplateValue;
    }

    /**
     * Transfers funds from the origin account to the destination account.
     *
     * <p>Only {@code userId}'s ownership of the origin is checked; the destination is credited
     * regardless of who owns it. A replay with the same key returns the cached debit leg without
     * moving funds again, and a different payload under the same key is ignored.
     *
     * <p>The timer wraps the idempotency executor and the retries, so it measures the whole call
     * including lock waits. Only the debit amount is recorded in the amount summary.
     *
     * @param idempotencyKey the idempotency key, never blank
     * @param userId the authenticated user identifier, checked against the origin's creator
     * @param request the transfer request, never {@code null}
     * @return the persisted {@code TRANSFER_DEBIT} leg, whose {@code referenceId} also identifies
     *     the credit leg
     * @throws AccountNotFoundException if either account does not exist, or the origin is not owned
     *     by {@code userId}
     * @throws com.miqu3iasg.banking.transaction.exception.SameAccountTransferException if origin
     *     and destination are the same account
     * @throws com.miqu3iasg.banking.account.exception.AccountBlockedException if either account is
     *     not {@code ACTIVE} (including {@code CLOSED})
     * @throws com.miqu3iasg.banking.account.exception.InsufficientFundsException if the origin
     *     balance is lower than the requested amount
     * @throws IllegalArgumentException if the amount is not strictly positive
     * @throws com.miqu3iasg.banking.shared.exception.InvalidCurrencyException if the currency code
     *     is not a known ISO 4217 value
     */
    @Observed(name = "transaction.transfer", contextualName = "TransferService.transfer")
    public TransactionResponse transfer(
            String idempotencyKey, UUID userId, TransferRequest request) {
        return metrics.timeTransfer(
                request.currency(),
                () ->
                        idempotentOperationExecutor.execute(
                                userId.toString(),
                                idempotencyKey,
                                OPERATION_TRANSFER,
                                TransactionResponse.class,
                                () -> executeTransfer(idempotencyKey, userId, request)));
    }

    /**
     * Runs one retryable attempt: lock both accounts, authorize the origin, move the money, persist
     * the pair and schedule the events.
     *
     * <p>The lock, ownership check, self-transfer guard, debit, credit and both inserts all share
     * the transaction opened by {@link #transactionTemplate}. A failure at any point rolls the
     * attempt back with no row written and no balance changed.
     *
     * @param idempotencyKey the idempotency key, copied onto both ledger rows
     * @param userId the authenticated user identifier
     * @param request the transfer request
     * @return the persisted debit leg mapped to a response
     */
    private TransactionResponse executeTransfer(
            String idempotencyKey, UUID userId, TransferRequest request) {
        return retryTemplate.execute(
                context -> {
                    context.setAttribute("originAccountId", request.originAccountId().toString());
                    context.setAttribute(
                            "destinationAccountId", request.destinationAccountId().toString());

                    return transactionTemplate.execute(
                            status -> {
                                TransactionEventPublisher.AccountPair accounts =
                                        loadAndLockAccounts(
                                                request.originAccountId(),
                                                request.destinationAccountId());

                                if (!accounts.origin().isOwnedBy(userId)) {
                                    metrics.recordError("account_not_found");
                                    throw new AccountNotFoundException(request.originAccountId());
                                }

                                if (accounts.origin()
                                        .getId()
                                        .equals(accounts.destination().getId())) {
                                    throw new SameAccountTransferException(
                                            request.originAccountId());
                                }

                                Money amount = Money.of(request.amount(), request.currency());

                                accounts.origin().debit(amount);
                                accounts.destination().credit(amount);

                                accountRepository.saveAll(
                                        List.of(accounts.origin(), accounts.destination()));

                                List<Transaction> transactions =
                                        transactionRepository.saveAll(
                                                Transaction.transfer(
                                                        accounts.origin().getId(),
                                                        accounts.destination().getId(),
                                                        amount,
                                                        request.description(),
                                                        idempotencyKey));

                                Transaction debitTransaction = transactions.get(0);

                                Transaction creditTransaction = transactions.get(1);

                                transactionEventPublisher.schedulePostCommitEvents(
                                        debitTransaction, creditTransaction, accounts);

                                log.info(
                                        "Transfer completed: origin={} destination={} amount={} referenceId={} debitTx={} creditTx={}",
                                        accounts.origin().getId(),
                                        accounts.destination().getId(),
                                        amount,
                                        debitTransaction.getReferenceId(),
                                        debitTransaction.getId(),
                                        creditTransaction.getId());

                                metrics.recordTransactionAmount(
                                        TransactionType.TRANSFER_DEBIT,
                                        request.currency(),
                                        request.amount().doubleValue());

                                return TransactionResponse.from(debitTransaction);
                            });
                });
    }

    /**
     * Locks both accounts in ascending UUID order and returns them in origin/destination order.
     *
     * <p>Sorting by UUID is what makes concurrent transfers over the same pair acquire the same
     * locks in the same sequence; changing the order reintroduces deadlock risk (ADR-003). A
     * self-transfer loads the same row twice, which is harmless because the second lock is already
     * held by this transaction.
     *
     * @param originId the account being debited
     * @param destinationId the account being credited
     * @return the pair in origin/destination order
     * @throws AccountNotFoundException if either ID does not exist
     */
    private TransactionEventPublisher.AccountPair loadAndLockAccounts(
            UUID originId, UUID destinationId) {
        List<UUID> sorted = sortedIds(originId, destinationId);

        Account first = loadLockedAccount(sorted.get(0));

        Account second = loadLockedAccount(sorted.get(1));

        boolean firstIsOrigin = first.getId().equals(originId);

        return new TransactionEventPublisher.AccountPair(
                firstIsOrigin ? first : second, firstIsOrigin ? second : first);
    }

    /**
     * Loads one account with a {@code PESSIMISTIC_WRITE} lock and fails if it does not exist.
     *
     * @param id the account identifier
     * @return the locked, managed account
     * @throws AccountNotFoundException if no row matches
     */
    private Account loadLockedAccount(UUID id) {
        return accountRepository
                .findByIdWithPessimisticLock(id)
                .orElseThrow(() -> new AccountNotFoundException(id));
    }

    /**
     * Returns the two IDs in ascending order.
     *
     * @param a one account identifier
     * @param b the other account identifier
     * @return a two-element list, smaller first
     */
    private static List<UUID> sortedIds(UUID a, UUID b) {
        return a.compareTo(b) <= 0 ? List.of(a, b) : List.of(b, a);
    }
}
