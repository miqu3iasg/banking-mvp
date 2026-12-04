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
 * <p>{@link #openAccount} and {@link #findById} are transactional. {@link #applyStatusAction} is
 * not annotated itself: each attempt delegates to {@code AccountStateTransitions.execute}, which
 * opens its own {@code REQUIRES_NEW} transaction, so the optimistic-lock retry always sees a fresh
 * version. Optimistic-lock conflicts are retried up to {@value #LOCK_RETRY_MAX_ATTEMPTS} attempts
 * through the {@code accountLockRetryTemplate} (ADR-003).
 */
@Slf4j
@Service
public class AccountService {

    /**
     * Maximum retry attempts for optimistic-lock conflicts. Attempt 1 is the initial try; attempts
     * 2–N are actual retries.
     */
    private static final int LOCK_RETRY_MAX_ATTEMPTS = 3;

    /** Account persistence and lookup. */
    private final AccountRepository accountRepository;

    /** Metrics for openings, lookups and transitions. */
    private final AccountMetrics metrics;

    /** Check-digit validation before an account is created. */
    private final DocumentValidator documentValidator;

    /** Applies the status mutation under an optimistic lock. */
    private final AccountStateTransitions accountStateTransitions;

    /** Produces the unique account number. */
    private final AccountNumberGenerator accountNumberGenerator;

    /**
     * Retry policy for optimistic-lock conflicts; qualified as {@code accountLockRetryTemplate}.
     */
    private final RetryTemplate retryTemplate;

    /**
     * Constructs an AccountService.
     *
     * @param accountRepositoryValue the account repository
     * @param metricsValue the account metrics
     * @param documentValidatorValue the CPF/CNPJ validator
     * @param accountStateTransitionsValue the transition executor
     * @param accountNumberGeneratorValue the account number generator
     * @param retryTemplateValue the retry template for lock conflicts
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
     * <p>Validates the document, rejects a duplicate document, generates an account number, and
     * persists the account with {@code createdBy} set to the caller. Runs at {@code
     * READ_COMMITTED}; a concurrent duplicate is caught as a {@link
     * DataIntegrityViolationException} and converted to the same {@link
     * AccountAlreadyExistsException}.
     *
     * <p>The log statements prefix the document with {@code ...} but pass the full value, so they
     * do not mask it.
     *
     * @param request the account creation request, never {@code null}
     * @param userId the authenticated user identifier
     * @return the created account response
     * @throws com.miqu3iasg.banking.shared.exception.BusinessException if the document is invalid
     * @throws AccountAlreadyExistsException if an account already exists for the document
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
     * <p>Sets {@code createdBy} to the caller before saving, so ownership checks work immediately.
     * A unique-constraint violation is translated into {@link AccountAlreadyExistsException}, which
     * closes the race left by the earlier existence check.
     *
     * @param request the account creation request
     * @param userId the authenticated user identifier
     * @return the saved account
     * @throws AccountAlreadyExistsException if the insert violates a uniqueness constraint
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
     * <p>A missing account and an account owned by somebody else produce the same exception, so the
     * endpoint does not reveal that an ID exists. The ownership filter is duplicated here instead
     * of using {@link Account#isOwnedBy(UUID)}.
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
     * <p>Reads the account first to enforce ownership and to fail fast with {@link
     * AccountNotFoundException} before any retry. The retry template then delegates the actual
     * mutation to {@code AccountStateTransitions}, which re-reads the row under a fresh
     * transaction.
     *
     * <p>Not transactional on purpose: the outer read and the inner {@code REQUIRES_NEW} transition
     * must not share a persistence context, otherwise a retry would reuse the stale version.
     *
     * <p>When the retry budget is exhausted the last exception is rethrown unchanged if it is a
     * {@link RuntimeException}; checked throwables are wrapped in a plain {@link RuntimeException}.
     *
     * @param id the account identifier
     * @param userId the authenticated user identifier
     * @param action the status action to apply
     * @return the updated account response
     * @throws AccountNotFoundException if the account does not exist or is not owned by the user
     * @throws com.miqu3iasg.banking.shared.exception.BusinessException if the transition is not
     *     allowed from the current status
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
