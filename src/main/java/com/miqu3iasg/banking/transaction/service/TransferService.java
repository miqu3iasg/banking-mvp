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
 * Service for transferring funds between accounts.
 *
 * <p>Acquires pessimistic write locks on both accounts in ascending UUID order (ADR-003) to prevent
 * deadlocks. All mutations occur within a {@link TransactionTemplate} for atomicity, coordinated
 * with idempotency via {@link IdempotentOperationExecutor}.
 */
@Slf4j
@Service
public class TransferService {

    /**
     * The Operation Transfer.
     *
     * @return the result.
     */
    private static final String OPERATION_TRANSFER = OperationType.TRANSFER.name();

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
     * Constructs a TransferService.
     *
     * @param accountRepositoryValue the accountRepositoryValue.
     * @param transactionRepositoryValue the transactionRepositoryValue.
     * @param metricsValue the metricsValue.
     * @param transactionEventPublisherValue the transactionEventPublisherValue.
     * @param idempotentOperationExecutorValue the idempotentOperationExecutorValue.
     * @param retryTemplateValue the retryTemplateValue.
     * @param transactionTemplateValue the transactionTemplateValue.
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
     * <p>The operation is idempotent: replaying the same key returns the cached response. Locks are
     * acquired in ascending UUID order to prevent deadlocks.
     *
     * @param idempotencyKey the idempotency key, never blank
     * @param userId the authenticated user identifier
     * @param request the transfer request, never {@code null}
     * @return the debit-leg transaction response
     */
    @Observed(name = "transaction.transfer", contextualName = "TransferService.transfer")
    public TransactionResponse transfer(
            String idempotencyKey, UUID userId, TransferRequest request) {
        return metrics.timeTransfer(
                request.currency(),
                () ->
                        idempotentOperationExecutor.execute(
                                idempotencyKey,
                                OPERATION_TRANSFER,
                                TransactionResponse.class,
                                () -> executeTransfer(idempotencyKey, userId, request)));
    }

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

    private TransactionEventPublisher.AccountPair loadAndLockAccounts(
            UUID originId, UUID destinationId) {
        List<UUID> sorted = sortedIds(originId, destinationId);

        Account first = loadLockedAccount(sorted.get(0));

        Account second = loadLockedAccount(sorted.get(1));

        boolean firstIsOrigin = first.getId().equals(originId);

        return new TransactionEventPublisher.AccountPair(
                firstIsOrigin ? first : second, firstIsOrigin ? second : first);
    }

    private Account loadLockedAccount(UUID id) {
        return accountRepository
                .findByIdWithPessimisticLock(id)
                .orElseThrow(() -> new AccountNotFoundException(id));
    }

    private static List<UUID> sortedIds(UUID a, UUID b) {
        return a.compareTo(b) <= 0 ? List.of(a, b) : List.of(b, a);
    }
}
