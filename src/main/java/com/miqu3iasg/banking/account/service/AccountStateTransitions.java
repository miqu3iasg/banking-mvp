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
 * Executes account status transitions with pessimistic write locking and metrics.
 *
 * <p>All transitions run in their own transaction ({@code Propagation.REQUIRES_NEW}) so the lock is
 * held for the duration of the transition.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AccountStateTransitions {

    /** The Account Repository. */
    private final AccountRepository accountRepository;

    /** The Metrics. */
    private final AccountMetrics metrics;

    /**
     * Executes the given action on the account identified by accountId.
     *
     * @param accountId the account identifier
     * @param action the action to apply
     * @return the saved account after the transition
     * @throws AccountNotFoundException if the account does not exist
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
