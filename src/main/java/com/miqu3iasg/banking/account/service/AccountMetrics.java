package com.miqu3iasg.banking.account.service;

import com.miqu3iasg.banking.account.domain.AccountType;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import com.miqu3iasg.banking.shared.observability.RetryMetrics;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Micrometer metrics for account operations.
 *
 * <p>Records account opening, status transitions, lock retries, lookup timers, error counters, and
 * an active accounts gauge.
 */
@Component
public class AccountMetrics implements RetryMetrics {

    /** Counter of successfully opened accounts, tagged by type. */
    private static final String ACCOUNTS_OPENED = "banking.accounts.opened.total";

    /** Counter of status transitions, tagged by action, type and result. */
    private static final String STATUS_TRANSITIONS = "banking.accounts.status.transitions.total";

    /** Counter of optimistic-lock retries, tagged by action and attempt number. */
    private static final String LOCK_RETRIES = "banking.accounts.lock.retries.total";

    /** End-to-end duration of opening an account. */
    private static final String OPEN_DURATION = "banking.accounts.open.duration.seconds";

    /** End-to-end duration of a status transition. */
    private static final String TRANSITION_DURATION =
            "banking.accounts.transition.duration.seconds";

    /** Duration of the DB write inside a status transition. */
    private static final String TRANSITION_DB_DURATION =
            "banking.accounts.transition.db.duration.seconds";

    /** Duration of an account lookup by ID. */
    private static final String LOOKUP_DURATION = "banking.accounts.lookup.duration.seconds";

    /** Counter of account operation errors, tagged by error code and class. */
    private static final String ERRORS = "banking.accounts.errors.total";

    /** Gauge of the current active account count; only present if a caller registers it. */
    private static final String ACTIVE_ACCOUNTS_GAUGE = "banking.accounts.active.gauge";

    /** Tag for the account type. */
    private static final String TAG_ACCOUNT_TYPE = "account_type";

    /** Tag for the lifecycle action name. */
    private static final String TAG_ACTION = "action";

    /** Tag for the operation outcome ({@code success} or {@code failure}). */
    private static final String TAG_RESULT = "result";

    /** Tag for the business error code, or {@code unknown}. */
    private static final String TAG_ERROR_CODE = "error_code";

    /** Tag for the exception simple name of a non-business failure. */
    private static final String TAG_ERROR_CLASS = "error_class";

    /** Tag for the 1-based retry attempt number. */
    private static final String TAG_RETRY_ATTEMPT = "retry_attempt";

    /** Result tag value for a successful operation. */
    private static final String RESULT_SUCCESS = "success";

    /** Result tag value for a failed operation. */
    private static final String RESULT_FAILURE = "failure";

    /** Registry that owns all meters of this component. */
    private final MeterRegistry registry;

    /**
     * Cache of DB-write timers keyed by action name. Built once per action and reused, avoiding a
     * builder allocation in the hot path.
     */
    private final ConcurrentHashMap<String, Timer> dbWriteTimers = new ConcurrentHashMap<>();

    /**
     * Constructs AccountMetrics with the given meter registry.
     *
     * @param registryValue the Micrometer registry that owns the meters
     */
    public AccountMetrics(MeterRegistry registryValue) {
        this.registry = registryValue;
    }

    /**
     * Records one optimistic-lock retry attempt.
     *
     * <p>Tags: {@code action} (lower-cased), {@code retry_attempt} (1-based).
     *
     * @param action the operation being retried
     * @param retryAttempt the attempt number that just failed
     */
    @Override
    public void recordLockRetry(String action, int retryAttempt) {
        Counter.builder(LOCK_RETRIES)
                .description("Total number of optimistic-lock retries by action and attempt number")
                .tag(TAG_ACTION, action.toLowerCase())
                .tag(TAG_RETRY_ATTEMPT, String.valueOf(retryAttempt))
                .register(registry)
                .increment();
    }

    /**
     * Times an account opening operation and records the outcome.
     *
     * <p>The timer publishes a percentile histogram with SLA buckets at 200 ms, 500 ms and 1 s. On
     * success the opened counter is incremented; on failure an error counter is incremented and the
     * exception is rethrown.
     *
     * @param type the account type tag
     * @param operation the operation to time
     * @param <T> the operation's return type
     * @return the operation's result
     */
    public <T> T timeAccountOpening(AccountType type, Supplier<T> operation) {
        Timer timer =
                Timer.builder(OPEN_DURATION)
                        .description("Time taken to open a new bank account")
                        .tag(TAG_ACCOUNT_TYPE, type.name().toLowerCase())
                        .publishPercentileHistogram()
                        .sla(Duration.ofMillis(200), Duration.ofMillis(500), Duration.ofSeconds(1))
                        .register(registry);

        try {
            T result = timer.record(operation);

            recordAccountOpened(type);

            return result;

        } catch (Exception e) {
            recordError(extractErrorCode(e), extractErrorClass(e));

            throw e;
        }
    }

    /**
     * Times a status transition end-to-end.
     *
     * <p>Records the success or failure counter and, on failure, an error counter before
     * rethrowing. A {@code null} account type is tagged as {@code unknown}.
     *
     * @param action the lifecycle action name
     * @param accountType the account type, or {@code null}
     * @param operation the operation to time
     * @param <T> the operation's return type
     * @return the operation's result
     */
    public <T> T timeStatusTransition(
            String action, AccountType accountType, Supplier<T> operation) {
        String accountTypeTag = accountType != null ? accountType.name().toLowerCase() : "unknown";

        Timer timer =
                Timer.builder(TRANSITION_DURATION)
                        .description("Time taken to apply a status transition end-to-end")
                        .tag(TAG_ACTION, action.toLowerCase())
                        .tag(TAG_ACCOUNT_TYPE, accountTypeTag)
                        .publishPercentileHistogram()
                        .sla(Duration.ofMillis(200), Duration.ofMillis(500), Duration.ofSeconds(1))
                        .register(registry);

        try {
            T result = timer.record(operation);

            recordStatusTransition(action, accountType, RESULT_SUCCESS);

            return result;

        } catch (Exception e) {
            recordStatusTransition(action, accountType, RESULT_FAILURE);

            recordError(extractErrorCode(e), extractErrorClass(e));

            throw e;
        }
    }

    /**
     * Times a status transition end-to-end without an account type tag.
     *
     * @param action the lifecycle action name
     * @param operation the operation to time
     * @param <T> the operation's return type
     * @return the operation's result
     */
    public <T> T timeStatusTransition(String action, Supplier<T> operation) {
        return timeStatusTransition(action, null, operation);
    }

    /**
     * Times the DB-layer write of a status transition: lock acquisition, mutation, and flush.
     *
     * <p>Intentionally distinct from {@link #timeStatusTransition(String, Supplier)}, which wraps
     * the whole service call, including the ownership read and the optimistic-lock retry loop. The
     * delta between the two surfaces DB write latency in isolation.
     *
     * <p>Timers are built once per action name and cached, so no Micrometer builder is allocated in
     * the hot path. SLA buckets are 50 ms, 150 ms and 500 ms. On failure an error counter is
     * incremented and the exception is rethrown.
     *
     * @param action the lifecycle action name, used as a low-cardinality tag
     * @param operation the DB write operation to time
     * @param <T> the operation's return type
     * @return the operation's result
     */
    public <T> T timeTransitionDbWrite(String action, Supplier<T> operation) {
        String actionKey = action.toLowerCase();

        Timer timer =
                dbWriteTimers.computeIfAbsent(
                        actionKey,
                        k ->
                                Timer.builder(TRANSITION_DB_DURATION)
                                        .description(
                                                "DB-layer latency of account status transition (lock acquisition + write)")
                                        .tag(TAG_ACTION, k)
                                        .publishPercentileHistogram()
                                        .sla(
                                                Duration.ofMillis(50),
                                                Duration.ofMillis(150),
                                                Duration.ofMillis(500))
                                        .register(registry));

        try {
            return timer.record(operation);
        } catch (Exception e) {
            recordError(extractErrorCode(e), extractErrorClass(e));

            throw e;
        }
    }

    /**
     * Times an account lookup by ID.
     *
     * <p>SLA buckets are 50 ms, 150 ms and 500 ms. Unlike the other helpers, a failure is not
     * counted here; the caller records the error.
     *
     * @param operation the lookup to time
     * @param <T> the operation's return type
     * @return the operation's result
     */
    public <T> T timeLookup(Supplier<T> operation) {
        return Timer.builder(LOOKUP_DURATION)
                .description("Time taken to look up an account by ID")
                .publishPercentileHistogram()
                .sla(Duration.ofMillis(50), Duration.ofMillis(150), Duration.ofMillis(500))
                .register(registry)
                .record(operation);
    }

    /**
     * Registers a gauge for the current number of active accounts.
     *
     * <p>Never called in production: the gauge is not wired to {@code
     * AccountRepository.countActiveAccounts()}, so the metric is absent unless a caller registers
     * it.
     *
     * @param supplier the value supplier
     */
    public void registerActiveAccountsGauge(Supplier<Number> supplier) {
        Gauge.builder(ACTIVE_ACCOUNTS_GAUGE, supplier)
                .description("Current number of accounts in ACTIVE status")
                .register(registry);
    }

    /**
     * Records an error with an empty error-class tag.
     *
     * @param errorCode the business error code, or {@code "unknown"}
     */
    void recordError(String errorCode) {
        recordError(errorCode, "");
    }

    /**
     * Increments the opened-accounts counter for a successful opening.
     *
     * @param type the account type tag
     */
    private void recordAccountOpened(AccountType type) {
        Counter.builder(ACCOUNTS_OPENED)
                .description("Total number of bank accounts opened")
                .tag(TAG_ACCOUNT_TYPE, type.name().toLowerCase())
                .tag(TAG_RESULT, RESULT_SUCCESS)
                .register(registry)
                .increment();
    }

    /**
     * Increments the status-transition counter.
     *
     * @param action the lifecycle action name
     * @param accountType the account type, or {@code null} for {@code unknown}
     * @param result {@code success} or {@code failure}
     */
    private void recordStatusTransition(String action, AccountType accountType, String result) {
        String accountTypeTag = accountType != null ? accountType.name().toLowerCase() : "unknown";

        Counter.builder(STATUS_TRANSITIONS)
                .description("Total number of account status transitions")
                .tag(TAG_ACTION, action.toLowerCase())
                .tag(TAG_ACCOUNT_TYPE, accountTypeTag)
                .tag(TAG_RESULT, result)
                .register(registry)
                .increment();
    }

    /**
     * Increments the error counter.
     *
     * @param errorCode the business error code, or {@code "unknown"}
     * @param errorClass the exception simple name for non-business failures, otherwise empty
     */
    private void recordError(String errorCode, String errorClass) {
        Counter.builder(ERRORS)
                .description("Total number of account operation errors")
                .tag(TAG_ERROR_CODE, errorCode)
                .tag(TAG_ERROR_CLASS, errorClass)
                .register(registry)
                .increment();
    }

    /**
     * Extracts the business error code from an exception.
     *
     * @param e the failure
     * @return the code, or {@code "unknown"} when it is not a {@link BusinessException}
     */
    private String extractErrorCode(Exception e) {
        return e instanceof BusinessException be ? be.getErrorCode() : "unknown";
    }

    /**
     * Extracts the exception class for non-business failures.
     *
     * @param e the failure
     * @return the simple class name, or an empty string for a {@link BusinessException}
     */
    private String extractErrorClass(Exception e) {
        return e instanceof BusinessException ? "" : e.getClass().getSimpleName();
    }
}
