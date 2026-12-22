package com.miqu3iasg.banking.transaction.service;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.shared.domain.Money;
import com.miqu3iasg.banking.shared.exception.AccountNotFoundException;
import com.miqu3iasg.banking.shared.idempotency.IdempotentOperationExecutor;
import com.miqu3iasg.banking.transaction.api.dto.DepositRequest;
import com.miqu3iasg.banking.transaction.api.dto.TransactionResponse;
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
 * Credits a single account and records the matching ledger row.
 *
 * <p>Locking is optimistic: {@code Account} carries a {@code @Version} column, and a concurrent
 * update fails at commit with an optimistic-lock exception. The whole unit of work runs inside a
 * {@link RetryTemplate} that retries only that exception and transient data-access failures,
 * traversing causes; the default budget is three attempts with exponential backoff and jitter
 * ({@code banking.retry.max-attempts}, {@code banking.retry.base-delay-ms}). Each attempt opens its
 * own transaction through {@link TransactionTemplate}, so a failed attempt writes nothing.
 *
 * <p>When the budget is exhausted the last exception propagates unchanged; it is not translated
 * into a business error and reaches the client as {@code 500 INTERNAL_ERROR}. ADR-003 explains why
 * deposits use optimistic locking while transfers use pessimistic locks.
 *
 * <p>The caller must own the account: a missing account and an account owned by another user both
 * fail with {@code AccountNotFoundException}, so the response does not disclose that the ID exists.
 *
 * <p>{@link IdempotentOperationExecutor} wraps the whole call, so a replay with a known key returns
 * the stored {@link TransactionResponse} without touching the balance. The completion event is
 * scheduled for after commit; no event is emitted for a rolled-back attempt.
 */
@Slf4j
@Service
public class DepositService {

    /** Operation label stored in {@code idempotency_keys.operation_type} and used in logs. */
    private static final String OPERATION_DEPOSIT = OperationType.DEPOSIT.name();

    /** Loads and saves the credited account. */
    private final AccountRepository accountRepository;

    /** Persists the ledger row. */
    private final TransactionRepository transactionRepository;

    /** Timer, amount summary and error counters for this operation. */
    private final TransactionMetrics metrics;

    /** Schedules the completion event to fire after the transaction commits. */
    private final TransactionEventPublisher transactionEventPublisher;

    /** Cache-hit, claim and response-cache coordinator for the idempotency key. */
    private final IdempotentOperationExecutor idempotentOperationExecutor;

    /** Opens one transaction per retry attempt. */
    private final TransactionTemplate transactionTemplate;

    /** Retries optimistic-lock and transient data-access failures of one attempt. */
    private final RetryTemplate retryTemplate;

    /**
     * Constructs a DepositService.
     *
     * @param accountRepositoryValue the account repository
     * @param transactionRepositoryValue the transaction repository
     * @param metricsValue the transaction metrics sink
     * @param transactionEventPublisherValue the post-commit event publisher
     * @param idempotentOperationExecutorValue the idempotency coordinator
     * @param transactionTemplateValue the transaction template used per attempt
     * @param retryTemplateValue the deposit-specific lock retry template, named {@code
     *     depositLockRetryTemplate}
     */
    public DepositService(
            AccountRepository accountRepositoryValue,
            TransactionRepository transactionRepositoryValue,
            TransactionMetrics metricsValue,
            TransactionEventPublisher transactionEventPublisherValue,
            IdempotentOperationExecutor idempotentOperationExecutorValue,
            TransactionTemplate transactionTemplateValue,
            @Qualifier("depositLockRetryTemplate") RetryTemplate retryTemplateValue) {
        this.accountRepository = accountRepositoryValue;
        this.transactionRepository = transactionRepositoryValue;
        this.metrics = metricsValue;
        this.transactionEventPublisher = transactionEventPublisherValue;
        this.idempotentOperationExecutor = idempotentOperationExecutorValue;
        this.transactionTemplate = transactionTemplateValue;
        this.retryTemplate = retryTemplateValue;
    }

    /**
     * Deposits funds into an account owned by the caller.
     *
     * <p>The response is the debit-free {@code CREDIT} ledger row. A replay with the same key
     * returns the cached response and does not credit the account again, even if the key is reused
     * with a different amount: the key alone is unique, so the first response wins.
     *
     * <p>The timer wraps the idempotency executor, so the measured duration includes any wait for a
     * concurrent request holding the same key.
     *
     * @param idempotencyKey the idempotency key, never blank
     * @param userId the authenticated user identifier, used for the ownership check
     * @param request the deposit request, never {@code null}
     * @return the persisted {@code CREDIT} transaction
     * @throws AccountNotFoundException if the account does not exist or is not owned by {@code
     *     userId}
     * @throws com.miqu3iasg.banking.account.exception.AccountBlockedException if the account is not
     *     {@code ACTIVE} (including {@code CLOSED})
     * @throws IllegalArgumentException if the amount is not strictly positive
     * @throws com.miqu3iasg.banking.shared.exception.InvalidCurrencyException if the currency code
     *     is not a known ISO 4217 value
     */
    @Observed(name = "transaction.deposit", contextualName = "DepositService.deposit")
    public TransactionResponse deposit(String idempotencyKey, UUID userId, DepositRequest request) {
        return metrics.timeDeposit(
                request.currency(),
                () ->
                        idempotentOperationExecutor.execute(
                                userId.toString(),
                                idempotencyKey,
                                OPERATION_DEPOSIT,
                                TransactionResponse.class,
                                () -> executeDeposit(idempotencyKey, userId, request)));
    }

    /**
     * Runs one retryable attempt: load, authorize, credit, persist and record metrics.
     *
     * <p>Everything below runs inside the transaction opened by {@link #transactionTemplate}, so
     * any failure rolls back both the balance change and the ledger row. The metrics for the amount
     * are recorded inside the transaction as well; a rollback after that point would leave the
     * summary over-counted by one observation.
     *
     * @param idempotencyKey the idempotency key, copied onto the ledger row
     * @param userId the authenticated user identifier
     * @param request the deposit request
     * @return the persisted transaction mapped to a response
     */
    private TransactionResponse executeDeposit(
            String idempotencyKey, UUID userId, DepositRequest request) {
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

                                account.credit(amount);
                                accountRepository.save(account);

                                Transaction saved =
                                        transactionRepository.save(
                                                Transaction.credit(
                                                        request.accountId(),
                                                        amount,
                                                        request.description(),
                                                        idempotencyKey));

                                transactionEventPublisher.schedulePostCommitEvent(saved);

                                metrics.recordTransactionAmount(
                                        TransactionType.CREDIT,
                                        request.currency(),
                                        request.amount().doubleValue());

                                log.info(
                                        "Deposit completed: account=[{}] amount=[{}] transactionId=[{}]",
                                        account.getId(),
                                        amount,
                                        saved.getId());

                                return TransactionResponse.from(saved);
                            });
                });
    }
}
