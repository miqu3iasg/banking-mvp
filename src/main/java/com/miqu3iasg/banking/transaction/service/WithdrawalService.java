package com.miqu3iasg.banking.transaction.service;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.shared.domain.Money;
import com.miqu3iasg.banking.shared.exception.AccountNotFoundException;
import com.miqu3iasg.banking.shared.idempotency.IdempotentOperationExecutor;
import com.miqu3iasg.banking.transaction.api.dto.TransactionResponse;
import com.miqu3iasg.banking.transaction.api.dto.WithdrawalRequest;
import com.miqu3iasg.banking.transaction.domain.Transaction;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import com.miqu3iasg.banking.transaction.repository.TransactionRepository;
import io.micrometer.observation.annotation.Observed;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Debits a single account and records the matching ledger row.
 *
 * <p>Locking is optimistic: {@code Account} carries a {@code @Version} column, and a concurrent
 * update fails at commit with an optimistic-lock exception. The attempt is wrapped in a {@link
 * RetryTemplate} that retries only that exception and transient data-access failures, traversing
 * causes; the default budget is three attempts with exponential backoff and jitter ({@code
 * banking.retry.max-attempts}). Each attempt opens its own transaction, so a rejected withdrawal
 * writes nothing and the balance is re-read from the database on the next attempt.
 *
 * <p>Balance and status are checked against the freshly loaded account inside that transaction: an
 * inactive account fails with {@code AccountBlockedException} and an insufficient balance with
 * {@code InsufficientFundsException}. When the retry budget is exhausted the last exception
 * propagates unchanged and the client sees {@code 500 INTERNAL_ERROR}.
 *
 * <p>Ownership is enforced against the caller; a missing account and an account owned by another
 * user both fail with {@code AccountNotFoundException}. ADR-003 explains why withdrawals use
 * optimistic locking while transfers use pessimistic locks.
 */
@Slf4j
@Service
public class WithdrawalService {

    /** Operation label stored in {@code idempotency_keys.operation_type} and used in logs. */
    private static final String OPERATION_TYPE = OperationType.WITHDRAWAL.name();

    /** Loads and saves the debited account. */
    private final AccountRepository accountRepository;

    /** Persists the ledger row. */
    private final TransactionRepository transactionRepository;

    /** Timer, amount summary and error counters for this operation. */
    private final TransactionMetrics metrics;

    /** Schedules the completion event to fire after the transaction commits. */
    private final TransactionEventPublisher transactionEventPublisher;

    /** Cache-hit, claim and response-cache coordinator for the idempotency key. */
    private final IdempotentOperationExecutor idempotentOperationExecutor;

    /** Retries optimistic-lock and transient data-access failures of one attempt. */
    private final RetryTemplate retryTemplate;

    /** Opens one transaction per retry attempt. */
    private final TransactionTemplate transactionTemplate;

    /**
     * Constructs a WithdrawalService.
     *
     * @param accountRepositoryValue the account repository
     * @param transactionRepositoryValue the transaction repository
     * @param metricsValue the transaction metrics sink
     * @param transactionEventPublisherValue the post-commit event publisher
     * @param idempotentOperationExecutorValue the idempotency coordinator
     * @param retryTemplateValue the withdrawal-specific lock retry template, named {@code
     *     withdrawalLockRetryTemplate}
     * @param transactionTemplateValue the transaction template used per attempt
     */
    public WithdrawalService(
            AccountRepository accountRepositoryValue,
            TransactionRepository transactionRepositoryValue,
            TransactionMetrics metricsValue,
            TransactionEventPublisher transactionEventPublisherValue,
            IdempotentOperationExecutor idempotentOperationExecutorValue,
            @Qualifier("withdrawalLockRetryTemplate") RetryTemplate retryTemplateValue,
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
     * Withdraws funds from an account owned by the caller.
     *
     * <p>The response is the persisted {@code DEBIT} ledger row. A replay with the same key returns
     * the cached response without debiting again; the key alone is unique, so a different amount
     * under the same key is ignored in favour of the first response.
     *
     * <p>The insufficient-funds check runs inside the retried transaction, so a retry after a
     * concurrent credit sees the new balance rather than a stale one. The timer wraps the
     * idempotency executor and therefore includes any wait for the same key.
     *
     * @param idempotencyKey the idempotency key, never blank
     * @param userId the authenticated user identifier, used for the ownership check
     * @param request the withdrawal request, never {@code null}
     * @return the persisted {@code DEBIT} transaction
     * @throws AccountNotFoundException if the account does not exist or is not owned by {@code
     *     userId}
     * @throws com.miqu3iasg.banking.account.exception.AccountBlockedException if the account is not
     *     {@code ACTIVE} (including {@code CLOSED})
     * @throws com.miqu3iasg.banking.account.exception.InsufficientFundsException if the balance is
     *     lower than the requested amount
     * @throws IllegalArgumentException if the amount is not strictly positive
     * @throws com.miqu3iasg.banking.shared.exception.InvalidCurrencyException if the currency code
     *     is not a known ISO 4217 value
     */
    @Observed(name = "transaction.withdraw", contextualName = "WithdrawalService.withdraw")
    public TransactionResponse withdraw(
            String idempotencyKey, UUID userId, WithdrawalRequest request) {
        return metrics.timeWithdrawal(
                request.currency(),
                () ->
                        idempotentOperationExecutor.execute(
                                userId.toString(),
                                idempotencyKey,
                                OPERATION_TYPE,
                                TransactionResponse.class,
                                () -> executeWithdrawal(idempotencyKey, userId, request)));
    }

    /**
     * Runs one retryable attempt: load, authorize, debit, persist and record metrics.
     *
     * <p>Everything below runs inside the transaction opened by {@link #transactionTemplate}, so a
     * rejected debit (blocked account or insufficient funds) rolls back without writing a ledger
     * row. The amount summary is recorded inside the transaction; an optimistic-lock failure at
     * commit leaves that observation counted even though the debit was discarded.
     *
     * @param idempotencyKey the idempotency key, copied onto the ledger row
     * @param userId the authenticated user identifier
     * @param request the withdrawal request
     * @return the persisted transaction mapped to a response
     */
    private TransactionResponse executeWithdrawal(
            String idempotencyKey, UUID userId, WithdrawalRequest request) {
        return retryTemplate.execute(
                context -> {
                    context.setAttribute("accountId", request.accountId().toString());

                    return transactionTemplate.execute(
                            status -> {
                                Account account =
                                        accountRepository
                                                .findById(request.accountId())
                                                .orElseThrow(
                                                        () ->
                                                                new AccountNotFoundException(
                                                                        request.accountId()));

                                if (!account.isOwnedBy(userId)) {
                                    metrics.recordError("account_not_found");
                                    throw new AccountNotFoundException(request.accountId());
                                }

                                Money amount = Money.of(request.amount(), request.currency());

                                account.debit(amount);
                                accountRepository.save(account);

                                Transaction saved =
                                        transactionRepository.save(
                                                Transaction.debit(
                                                        request.accountId(),
                                                        amount,
                                                        request.description(),
                                                        idempotencyKey));

                                transactionEventPublisher.schedulePostCommitEvent(saved);

                                metrics.recordTransactionAmount(
                                        TransactionType.DEBIT,
                                        request.currency(),
                                        request.amount().doubleValue());

                                log.info(
                                        "Withdrawal completed: account={} amount={} transactionId={}",
                                        account.getId(),
                                        amount,
                                        saved.getId());

                                return TransactionResponse.from(saved);
                            });
                });
    }
}
