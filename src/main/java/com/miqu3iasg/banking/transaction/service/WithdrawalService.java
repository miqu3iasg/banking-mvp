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
 * Service for withdrawing funds from an account.
 *
 * <p>Uses optimistic locking via {@code @Version} with retry (up to 3 attempts, per ADR-003). All
 * mutations occur within a {@link TransactionTemplate} for atomicity, coordinated with idempotency
 * via {@link IdempotentOperationExecutor}.
 */
@Slf4j
@Service
public class WithdrawalService {

    /**
     * The Operation Type.
     *
     * @return the result.
     */
    private static final String OPERATION_TYPE = OperationType.WITHDRAWAL.name();

    /** The Account Repository. */
    private final AccountRepository accountRepository;

    /** The Transaction Repository. */
    private final TransactionRepository transactionRepository;

    /** The Metrics. */
    private final TransactionMetrics metrics;

    /** The Transaction Event Publisher. */
    private final TransactionEventPublisher transactionEventPublisher;

    /** The Idempotent Operation Executor. */
    private final IdempotentOperationExecutor idempotentOperationExecutor;

    /** The Retry Template. */
    private final RetryTemplate retryTemplate;

    /** The Transaction Template. */
    private final TransactionTemplate transactionTemplate;

    /**
     * Constructs a WithdrawalService.
     *
     * @param accountRepositoryValue the accountRepositoryValue.
     * @param transactionRepositoryValue the transactionRepositoryValue.
     * @param metricsValue the metricsValue.
     * @param transactionEventPublisherValue the transactionEventPublisherValue.
     * @param idempotentOperationExecutorValue the idempotentOperationExecutorValue.
     * @param retryTemplateValue the retryTemplateValue.
     * @param transactionTemplateValue the transactionTemplateValue.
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
     * Withdraws funds from an account.
     *
     * <p>The operation is idempotent: replaying the same key returns the cached response.
     * Optimistic-lock conflicts are retried via {@link #retryTemplate}.
     *
     * @param idempotencyKey the idempotency key, never blank
     * @param userId the authenticated user identifier
     * @param request the withdrawal request, never {@code null}
     * @return the transaction response
     */
    @Observed(name = "transaction.withdraw", contextualName = "WithdrawalService.withdraw")
    public TransactionResponse withdraw(
            String idempotencyKey, UUID userId, WithdrawalRequest request) {
        return metrics.timeWithdrawal(
                request.currency(),
                () ->
                        idempotentOperationExecutor.execute(
                                idempotencyKey,
                                OPERATION_TYPE,
                                TransactionResponse.class,
                                () -> executeWithdrawal(idempotencyKey, userId, request)));
    }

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
