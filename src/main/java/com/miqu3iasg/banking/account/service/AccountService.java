package com.miqu3iasg.banking.account.service;

import com.miqu3iasg.banking.account.api.dto.AccountResponse;
import com.miqu3iasg.banking.account.api.dto.CreateAccountRequest;
import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.domain.AccountAction;
import com.miqu3iasg.banking.account.exception.AccountAlreadyExistsException;
import com.miqu3iasg.banking.account.exception.AccountFaultCode;
import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.compliance.document.DocumentValidator;
import com.miqu3iasg.banking.shared.exception.AccountNotFoundException;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service for account lifecycle operations: opening, lookup, and status transitions.
 *
 * <p>All mutating methods are transactional. Optimistic-lock conflicts on status transitions are
 * retried via a dedicated {@link RetryTemplate} (up to 3 attempts, per ADR-003).
 */
@Slf4j
@Service
public class AccountService {

    /**
     * Maximum retry attempts for optimistic-lock conflicts. Attempt 1 is the initial try; attempts
     * 2–N are actual retries.
     */
    private static final int LOCK_RETRY_MAX_ATTEMPTS = 3;

    /** The Account Repository. */
    private final AccountRepository accountRepository;

    /** The Metrics. */
    private final AccountMetrics metrics;

    /** The Document Validator. */
    private final DocumentValidator documentValidator;

    /** The Account State Transitions. */
    private final AccountStateTransitions accountStateTransitions;

    /** The Account Number Generator. */
    private final AccountNumberGenerator accountNumberGenerator;

    /** The Retry Template. */
    private final RetryTemplate retryTemplate;

    /**
     * Constructs an AccountService.
     *
     * @param accountRepositoryValue the accountRepositoryValue.
     * @param metricsValue the metricsValue.
     * @param documentValidatorValue the documentValidatorValue.
     * @param accountStateTransitionsValue the accountStateTransitionsValue.
     * @param accountNumberGeneratorValue the accountNumberGeneratorValue.
     * @param retryTemplateValue the retryTemplateValue.
     */
    public AccountService(
            AccountRepository accountRepositoryValue,
            AccountMetrics metricsValue,
            DocumentValidator documentValidatorValue,
            AccountStateTransitions accountStateTransitionsValue,
            AccountNumberGenerator accountNumberGeneratorValue,
            @Qualifier("accountLockRetryTemplate") RetryTemplate retryTemplateValue) {
        this.accountRepository = accountRepositoryValue;
        this.metrics = metricsValue;
        this.documentValidator = documentValidatorValue;
        this.accountStateTransitions = accountStateTransitionsValue;
        this.accountNumberGenerator = accountNumberGeneratorValue;
        this.retryTemplate = retryTemplateValue;
    }

    /**
     * Opens a new bank account for the given user.
     *
     * @param request the account creation request, never {@code null}
     * @param userId the authenticated user identifier
     * @return the created account response
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AccountResponse openAccount(CreateAccountRequest request, UUID userId) {
        return metrics.timeAccountOpening(
                request.type(),
                () -> {
                    documentValidator.validate(request.documentNumber());

                    log.info(
                            "Opening {} account for document ...{}",
                            request.type(),
                            request.documentNumber());

                    if (accountRepository.existsByDocumentNumber(request.documentNumber())) {
                        log.warn(
                                "Account opening rejected; document already registered [document={}]",
                                request.documentNumber());
                        throw new AccountAlreadyExistsException(request.documentNumber());
                    }

                    Account saved = provisionAccount(request, userId);

                    log.info(
                            "Account opened [accountNumber={}, type={}, document=...{}]",
                            saved.getAccountNumber(),
                            saved.getType(),
                            request.documentNumber());

                    return AccountResponse.from(saved);
                });
    }

    /**
     * Provisions a new account entity and persists it.
     *
     * @param request the account creation request
     * @param userId the authenticated user identifier
     * @return the saved account
     */
    private Account provisionAccount(CreateAccountRequest request, UUID userId) {
        Account account =
                Account.open(
                        accountNumberGenerator.generate(),
                        request.type(),
                        request.holderName(),
                        request.documentNumber(),
                        request.email());
        account.setCreatedBy(userId);

        try {
            return accountRepository.save(account);
        } catch (DataIntegrityViolationException ex) {
            log.warn(
                    "Duplicate account detected at persistence layer [document=...{}]",
                    request.documentNumber());

            throw new AccountAlreadyExistsException(request.documentNumber());
        }
    }

    /**
     * Finds an account by ID for the given user.
     *
     * @param accountId the account identifier
     * @param userId the authenticated user identifier
     * @return the account response
     * @throws AccountNotFoundException if the account does not exist or is not owned by the user
     */
    @Transactional(readOnly = true)
    public AccountResponse findById(UUID accountId, UUID userId) {
        return metrics.timeLookup(
                () ->
                        accountRepository
                                .findById(accountId)
                                .filter(
                                        account ->
                                                account.getCreatedBy() != null
                                                        && account.getCreatedBy().equals(userId))
                                .map(AccountResponse::from)
                                .orElseThrow(
                                        () -> {
                                            metrics.recordError(
                                                    AccountFaultCode.ACCOUNT_NOT_FOUND.getCode());
                                            return new AccountNotFoundException(accountId);
                                        }));
    }

    /**
     * Applies a status action (block, unblock, close) to an account.
     *
     * @param id the account identifier
     * @param userId the authenticated user identifier
     * @param action the status action to apply
     * @return the updated account response
     */
    public AccountResponse applyStatusAction(UUID id, UUID userId, AccountAction action) {
        return metrics.timeStatusTransition(
                action.name(),
                () -> {
                    log.info("Applying action {} to account {} by user {}", action, id, userId);

                    Account account =
                            accountRepository
                                    .findById(id)
                                    .filter(
                                            a ->
                                                    a.getCreatedBy() != null
                                                            && a.getCreatedBy().equals(userId))
                                    .orElseThrow(() -> new AccountNotFoundException(id));

                    Account saved =
                            retryTemplate.execute(
                                    context -> {
                                        context.setAttribute("action", action.name());
                                        context.setAttribute("accountId", id.toString());

                                        return accountStateTransitions.execute(id, action);
                                    },
                                    context -> {
                                        Throwable lastThrowable = context.getLastThrowable();

                                        log.error(
                                                "Exhausted {} retry attempts for action {} on account {}",
                                                LOCK_RETRY_MAX_ATTEMPTS,
                                                action,
                                                id,
                                                lastThrowable);

                                        metrics.recordError(
                                                lastThrowable instanceof BusinessException be
                                                        ? be.getErrorCode()
                                                        : "lock_retry_exhausted");

                                        if (lastThrowable instanceof RuntimeException re) throw re;

                                        throw new RuntimeException(lastThrowable);
                                    },
                                    new AccountIdRetryState(id));

                    return AccountResponse.from(saved);
                });
    }
}
