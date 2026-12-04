package com.miqu3iasg.banking.account.service;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.domain.AccountAction;
import com.miqu3iasg.banking.account.domain.AccountStatus;
import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.shared.exception.AccountNotFoundException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Executes one account status transition under an optimistic lock and records its metrics.
 *
 * <p>Each call runs in its own transaction ({@code Propagation.REQUIRES_NEW}), started by {@code
 * AccountService.applyStatusAction} through the retry template. A fresh transaction per attempt is
 * what makes the retry work: a rolled-back attempt never leaves a stale entity in the caller's
 * persistence context.
 *
 * <p>The lock is optimistic ({@code LockModeType.OPTIMISTIC}): the row is not blocked, and a
 * concurrent modification surfaces as an optimistic-lock failure at flush time, which the caller
 * retries. This class does not retry by itself.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AccountStateTransitions {

    /** Source of the account row, read with an optimistic lock. */
    private final AccountRepository accountRepository;

    /** Records the DB-write timing and error counters for the transition. */
    private final AccountMetrics metrics;

    /**
     * Executes the given action on the account identified by accountId.
     *
     * <p>Reads the account, records the previous status, applies the action (which validates the
     * transition), saves, and logs the before/after status and version. The save is what triggers
     * the optimistic-lock check.
     *
     * @param accountId the account identifier
     * @param action the action to apply
     * @return the saved account after the transition
     * @throws AccountNotFoundException if the account does not exist
     * @throws com.miqu3iasg.banking.shared.exception.BusinessException if the transition is not
     *     allowed from the current status
     * @throws org.springframework.dao.OptimisticLockingFailureException if a concurrent update won
     *     the race; the caller retries
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Account execute(UUID accountId, AccountAction action) {
        return metrics.timeTransitionDbWrite(
                action.name(),
                () -> {
                    Account account =
                            accountRepository
                                    .findByIdWithOptimisticLock(accountId)
                                    .orElseThrow(() -> new AccountNotFoundException(accountId));

                    AccountStatus previousStatus = account.getStatus();

                    log.debug(
                            "Executing {} on account {} [currentStatus={}, version={}]",
                            action,
                            account.getAccountNumber(),
                            previousStatus,
                            account.getVersion());

                    action.apply(account);

                    Account saved = accountRepository.save(account);

                    log.info(
                            "Status transition persisted [accountNumber={}, action={}, previousStatus={}, newStatus={}, version={}]",
                            saved.getAccountNumber(),
                            action,
                            previousStatus,
                            saved.getStatus(),
                            saved.getVersion());

                    return saved;
                });
    }
}
