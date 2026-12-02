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
 * Service for depositing funds into an account.
 *
 * <p>Uses optimistic locking via {@code @Version} with retry (up to 3 attempts, per ADR-003). All
 * mutations occur within a {@link TransactionTemplate} for atomicity, coordinated with idempotency
 * via {@link IdempotentOperationExecutor}.
 */
@Slf4j
@Service
public class DepositService {

    /**
     * The Operation Deposit.
     *
     * @return the result.
     */
    private static final String OPERATION_DEPOSIT = OperationType.DEPOSIT.name();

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

    /** The Transaction Template. */
    private final TransactionTemplate transactionTemplate;

    /** The Retry Template. */
    private final RetryTemplate retryTemplate;

    /**
     * Constructs a DepositService.
     *
     * @param accountRepositoryValue the accountRepositoryValue.
     * @param transactionRepositoryValue the transactionRepositoryValue.
     * @param metricsValue the metricsValue.
     * @param transactionEventPublisherValue the transactionEventPublisherValue.
     * @param idempotentOperationExecutorValue the idempotentOperationExecutorValue.
     * @param transactionTemplateValue the transactionTemplateValue.
     * @param retryTemplateValue the retryTemplateValue.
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
     * Deposits funds into an account.
     *
     * <p>The operation is idempotent: replaying the same key returns the cached response.
     * Optimistic-lock conflicts are retried via {@link #retryTemplate}.
     *
     * @param idempotencyKey the idempotency key, never blank
     * @param userId the authenticated user identifier
     * @param request the deposit request, never {@code null}
     * @return the transaction response
     */
    @Observed(name = "transaction.deposit", contextualName = "DepositService.deposit")
    public TransactionResponse deposit(String idempotencyKey, UUID userId, DepositRequest request) {
        return metrics.timeDeposit(
                request.currency(),
                () ->
                        idempotentOperationExecutor.execute(
                                idempotencyKey,
                                OPERATION_DEPOSIT,
                                TransactionResponse.class,
                                () -> executeDeposit(idempotencyKey, userId, request)));
    }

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
