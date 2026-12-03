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

    /** The Accounts Opened. */
    private static final String ACCOUNTS_OPENED = "banking.accounts.opened.total";

    /** The Status Transitions. */
    private static final String STATUS_TRANSITIONS = "banking.accounts.status.transitions.total";

    /** The Lock Retries. */
    private static final String LOCK_RETRIES = "banking.accounts.lock.retries.total";

    /** The Open Duration. */
    private static final String OPEN_DURATION = "banking.accounts.open.duration.seconds";

    /** The Transition Duration. */
    private static final String TRANSITION_DURATION =
            "banking.accounts.transition.duration.seconds";

    /** The Transition Db Duration. */
    private static final String TRANSITION_DB_DURATION =
            "banking.accounts.transition.db.duration.seconds";

    /** The Lookup Duration. */
    private static final String LOOKUP_DURATION = "banking.accounts.lookup.duration.seconds";

    /** The Errors. */
    private static final String ERRORS = "banking.accounts.errors.total";

    /** The Active Accounts Gauge. */
    private static final String ACTIVE_ACCOUNTS_GAUGE = "banking.accounts.active.gauge";

    /** The Tag Account Type. */
    private static final String TAG_ACCOUNT_TYPE = "account_type";

    /** The Tag Action. */
    private static final String TAG_ACTION = "action";

    /** The Tag Result. */
    private static final String TAG_RESULT = "result";

    /** The Tag Error Code. */
    private static final String TAG_ERROR_CODE = "error_code";

    /** The Tag Error Class. */
    private static final String TAG_ERROR_CLASS = "error_class";

    /** The Tag Retry Attempt. */
    private static final String TAG_RETRY_ATTEMPT = "retry_attempt";

    /** The Result Success. */
    private static final String RESULT_SUCCESS = "success";

    /** The Result Failure. */
    private static final String RESULT_FAILURE = "failure";

    /** The Registry. */
    private final MeterRegistry registry;

    /**
     * Cache of DB-write timers keyed by action name. Built once per action, reused on every
     * subsequent call — no builder allocation in the hot path.
     *
     * @return the result.
     */
    private final ConcurrentHashMap<String, Timer> dbWriteTimers = new ConcurrentHashMap<>();

    /**
     * Constructs AccountMetrics with the given meter registry.
     *
     * @param registryValue the registryValue.
     */
    public AccountMetrics(MeterRegistry registryValue) {
        this.registry = registryValue;
    }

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
     * /** /** Times an account opening operation and records the result. / /
     *
     * @param <T> the type parameter T.
     * @param type the account type tag..
     * @param operation the operation to time..
     * @return the timed result.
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
     * /** /** Times a status transition end-to-end. / /
     *
     * @param <T> the type parameter T.
     * @param action the lifecycle action name..
     * @param accountType the account type, or {@code null}..
     * @param operation the operation to time..
     * @return the timed result.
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
     * /** /** Times a status transition end-to-end without an account type tag. / /
     *
     * @param <T> the type parameter T.
     * @param action the lifecycle action name..
     * @param operation the operation to time..
     * @return the timed result.
     */
    public <T> T timeStatusTransition(String action, Supplier<T> operation) {
        return timeStatusTransition(action, null, operation);
    }

    /**
     * /** /** Times the DB-layer write of a status transition: lock acquisition, mutation, and
     * flush.
     *
     * <p>This is intentionally distinct from {@link #timeStatusTransition(String, Supplier)}, which
     * times the full end-to-end transition including idempotency checks and outbox persistence. The
     * delta between the two surfaces DB write latency in isolation — critical for separating a slow
     * database from a slow application layer at scale.
     *
     * <p>Timers are built once per action name and cached — no Micrometer builder is allocated
     * inside the hot path.
     *
     * <p>SLOs are tighter than the end-to-end transition SLOs: the DB write alone should complete
     * within 150ms under normal conditions. A breach of the 500ms bucket is a signal to investigate
     * lock contention or DB degradation. / /
     *
     * @param <T> the type parameter T.
     * @param action the lifecycle action name, used as a low-cardinality tag..
     * @param operation the DB write operation to time..
     * @return the timed result.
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
     * /** /** Times an account lookup by ID. / /
     *
     * @param <T> the type parameter T.
     * @param operation the operation to time..
     * @return the timed result.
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
     * @param supplier the value supplier
     */
    public void registerActiveAccountsGauge(Supplier<Number> supplier) {
        Gauge.builder(ACTIVE_ACCOUNTS_GAUGE, supplier)
                .description("Current number of accounts in ACTIVE status")
                .register(registry);
    }

    void recordError(String errorCode) {
        recordError(errorCode, "");
    }

    private void recordAccountOpened(AccountType type) {
        Counter.builder(ACCOUNTS_OPENED)
                .description("Total number of bank accounts opened")
                .tag(TAG_ACCOUNT_TYPE, type.name().toLowerCase())
                .tag(TAG_RESULT, RESULT_SUCCESS)
                .register(registry)
                .increment();
    }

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

    private void recordError(String errorCode, String errorClass) {
        Counter.builder(ERRORS)
                .description("Total number of account operation errors")
                .tag(TAG_ERROR_CODE, errorCode)
                .tag(TAG_ERROR_CLASS, errorClass)
                .register(registry)
                .increment();
    }

    private String extractErrorCode(Exception e) {
        return e instanceof BusinessException be ? be.getErrorCode() : "unknown";
    }

    private String extractErrorClass(Exception e) {
        return e instanceof BusinessException ? "" : e.getClass().getSimpleName();
    }
}
