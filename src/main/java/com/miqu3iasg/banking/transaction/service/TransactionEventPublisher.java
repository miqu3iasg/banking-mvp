package com.miqu3iasg.banking.transaction.service;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.transaction.domain.Transaction;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Publishes transaction completion events after a transaction commits.
 *
 * <p>Events are scheduled via {@link TransactionSynchronizationManager#registerSynchronization} so
 * they are only published after the enclosing transaction commits successfully.
 */
@Component
@RequiredArgsConstructor
public class TransactionEventPublisher {

    /** The Event Publisher. */
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Schedules a single-account transaction completion event for publication after commit.
     *
     * @param transaction the completed transaction, never {@code null}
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
     * Schedules transfer leg completion events for publication after commit. Publishes one event
     * for the debit leg and one for the credit leg.
     *
     * @param debitTransaction the debit-leg transaction, never {@code null}
     * @param creditTransaction the credit-leg transaction, never {@code null}
     * @param accounts the account pair, never {@code null}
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
     * Pair of accounts involved in a transfer.
     *
     * @param origin the origin account
     * @param destination the destination account
     */
    public record AccountPair(Account origin, Account destination) {}
}
