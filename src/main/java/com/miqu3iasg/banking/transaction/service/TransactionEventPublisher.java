package com.miqu3iasg.banking.transaction.service;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.transaction.domain.Transaction;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Publishes transaction completion events after the enclosing transaction commits.
 *
 * <p>Events are scheduled with {@link TransactionSynchronizationManager#registerSynchronization};
 * the {@code afterCommit} hook runs once the business transaction is durable, so listeners never
 * see an event for a rolled-back transfer. Nothing is emitted when no transaction is active — the
 * registration would fail first, with {@link IllegalStateException}.
 *
 * <p>Delivery is synchronous, in the committing thread. A listener that throws propagates out of
 * {@code commit} to the caller <em>after</em> the data has been committed, so the caller can
 * receive an error for work that is already persisted.
 */
@Component
@RequiredArgsConstructor
public class TransactionEventPublisher {

    /** Spring's in-process publisher; listeners run in the committing thread. */
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Schedules a single-account transaction completion event for publication after commit.
     *
     * @param transaction the completed transaction, never {@code null}
     * @throws IllegalStateException if called outside an active transaction, because there is no
     *     synchronization to register with
     */
    public void schedulePostCommitEvent(Transaction transaction) {
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        eventPublisher.publishEvent(
                                TransactionCompletedEvent.ofSingleAccount(transaction));
                    }
                });
    }

    /**
     * Schedules both transfer-leg events for publication after commit.
     *
     * <p>Publishes the debit leg first and the credit leg second, both in the same {@code
     * afterCommit} callback; a synchronous listener sees that order, an asynchronous one does not
     * necessarily. The debit event names the destination as counterpart, the credit event the
     * origin.
     *
     * @param debitTransaction the debit-leg transaction, never {@code null}
     * @param creditTransaction the credit-leg transaction, never {@code null}
     * @param accounts the pair used to resolve each leg's counterpart, never {@code null}
     * @throws IllegalStateException if called outside an active transaction
     */
    public void schedulePostCommitEvents(
            Transaction debitTransaction, Transaction creditTransaction, AccountPair accounts) {
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        eventPublisher.publishEvent(
                                TransactionCompletedEvent.ofTransferLeg(
                                        debitTransaction, accounts.destination().getId()));

                        eventPublisher.publishEvent(
                                TransactionCompletedEvent.ofTransferLeg(
                                        creditTransaction, accounts.origin().getId()));
                    }
                });
    }

    /**
     * Pair of managed accounts involved in a transfer, in origin/destination order.
     *
     * <p>An {@code AccountPair} is produced by {@code TransferService} after both rows are locked;
     * the entities stay attached to the transaction's persistence context.
     *
     * @param origin the account being debited
     * @param destination the account being credited
     */
    public record AccountPair(Account origin, Account destination) {}
}
