package com.miqu3iasg.banking.transaction.service;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import com.miqu3iasg.banking.shared.observability.RetryMetrics;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Micrometer metrics for transaction operations.
 *
 * <p>Records transaction completion/failure counters, duration timers, amount distribution
 * summaries, idempotency hit counters, lock retry counters, error counters, and a pending
 * transactions gauge.
 */
@Component
public class TransactionMetrics implements RetryMetrics {

    /** The Transactions Completed. */
    private static final String TRANSACTIONS_COMPLETED = "banking.transactions.completed.total";

    /** The Transactions Failed. */
    private static final String TRANSACTIONS_FAILED = "banking.transactions.failed.total";

    /** The Idempotency Hits. */
    private static final String IDEMPOTENCY_HITS = "banking.transactions.idempotency.hits.total";

    /** The Transaction Duration. */
    private static final String TRANSACTION_DURATION = "banking.transactions.duration.seconds";

    /** The Transaction Amount. */
    private static final String TRANSACTION_AMOUNT = "banking.transactions.amount";

    /** The Pending Transactions. */
    private static final String PENDING_TRANSACTIONS = "banking.transactions.pending.gauge";

    /** The Errors. */
    private static final String ERRORS = "banking.transactions.errors.total";

    /** The Lock Retries. */
    private static final String LOCK_RETRIES = "banking.transactions.lock.retries.total";

    /** The Tag Type. */
    private static final String TAG_TYPE = "type";

    /** The Tag Result. */
    private static final String TAG_RESULT = "result";

    /** The Tag Error Code. */
    private static final String TAG_ERROR_CODE = "error_code";

    /** The Tag Currency. */
    private static final String TAG_CURRENCY = "currency";

    /** The Tag Action. */
    private static final String TAG_ACTION = "action";

    /** The Tag Retry Attempt. */
    private static final String TAG_RETRY_ATTEMPT = "retry_attempt";

    /** The Result Success. */
    private static final String RESULT_SUCCESS = "success";

    /** The Result Failure. */
    private static final String RESULT_FAILURE = "failure";

    /** The Registry. */
    private final MeterRegistry registry;

    /**
     * Constructs TransactionMetrics with the given meter registry.
     *
     * @param registryValue the registryValue.
     */
    public TransactionMetrics(MeterRegistry registryValue) {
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
     * /** /** Times a deposit operation. / /
     *
     * @param <T> the type parameter T.
     * @param currency the currency tag..
     * @param operation the operation to time..
     * @return the timed result.
     */
    public <T> T timeDeposit(String currency, Supplier<T> operation) {
        return timeTransaction(OperationType.DEPOSIT, currency, operation);
    }

    /**
     * /** /** Times a withdrawal operation. / /
     *
     * @param <T> the type parameter T.
     * @param currency the currency tag..
     * @param operation the operation to time..
     * @return the timed result.
     */
    public <T> T timeWithdrawal(String currency, Supplier<T> operation) {
        return timeTransaction(OperationType.WITHDRAWAL, currency, operation);
    }

    /**
     * /** /** Times a transfer operation. / /
     *
     * @param <T> the type parameter T.
     * @param currency the currency tag..
     * @param operation the operation to time..
     * @return the timed result.
     */
    public <T> T timeTransfer(String currency, Supplier<T> operation) {
        return timeTransaction(OperationType.TRANSFER, currency, operation);
    }

    /**
     * /** /** Times a transaction operation end-to-end. / /
     *
     * @param <T> the type parameter T.
     * @param type the operation type..
     * @param currency the currency tag..
     * @param operation the operation to time..
     * @return the timed result.
     */
    public <T> T timeTransaction(OperationType type, String currency, Supplier<T> operation) {
        Timer timer =
                Timer.builder(TRANSACTION_DURATION)
                        .description("Time taken to process a transaction end-to-end")
                        .tag(TAG_TYPE, type.name().toLowerCase())
                        .tag(TAG_CURRENCY, currency.toUpperCase())
                        .publishPercentileHistogram()
                        .sla(
                                Duration.ofMillis(100),
                                Duration.ofMillis(300),
                                Duration.ofMillis(500),
                                Duration.ofSeconds(1))
                        .register(registry);

        try {
            T result = timer.record(operation);
            recordCompleted(type, currency);
            return result;
        } catch (Exception e) {
            recordFailed(type, currency);
            recordError(extractErrorCode(e));
            throw e;
        }
    }

    /**
     * Records the amount of a transaction.
     *
     * @param type the transaction type tag
     * @param currency the currency tag
     * @param amount the transaction amount
     */
    public void recordTransactionAmount(TransactionType type, String currency, double amount) {
        DistributionSummary.builder(TRANSACTION_AMOUNT)
                .description("Distribution of transaction amounts")
                .tag(TAG_TYPE, type.name().toLowerCase())
                .tag(TAG_CURRENCY, currency.toUpperCase())
                .publishPercentileHistogram()
                .register(registry)
                .record(amount);
    }

    /**
     * Records an idempotency hit.
     *
     * @param type the transaction type tag
     */
    public void recordIdempotencyHit(TransactionType type) {
        Counter.builder(IDEMPOTENCY_HITS)
                .description("Total number of requests that returned a cached idempotent response")
                .tag(TAG_TYPE, type.name().toLowerCase())
                .register(registry)
                .increment();
    }

    /**
     * Registers a gauge for the current number of pending transactions.
     *
     * @param supplier the value supplier
     */
    public void registerPendingTransactionsGauge(Supplier<Number> supplier) {
        Gauge.builder(PENDING_TRANSACTIONS, supplier)
                .description("Current number of transactions in PENDING status")
                .register(registry);
    }

    private void recordCompleted(OperationType type, String currency) {
        Counter.builder(TRANSACTIONS_COMPLETED)
                .description("Total number of successfully completed transactions")
                .tag(TAG_TYPE, type.name().toLowerCase())
                .tag(TAG_CURRENCY, currency.toUpperCase())
                .tag(TAG_RESULT, RESULT_SUCCESS)
                .register(registry)
                .increment();
    }

    private void recordFailed(OperationType type, String currency) {
        Counter.builder(TRANSACTIONS_FAILED)
                .description("Total number of failed transactions")
                .tag(TAG_TYPE, type.name().toLowerCase())
                .tag(TAG_CURRENCY, currency.toUpperCase())
                .tag(TAG_RESULT, RESULT_FAILURE)
                .register(registry)
                .increment();
    }

    void recordError(String errorCode) {
        Counter.builder(ERRORS)
                .description("Total number of transaction operation errors")
                .tag(TAG_ERROR_CODE, errorCode)
                .register(registry)
                .increment();
    }

    private String extractErrorCode(Exception e) {
        return e instanceof BusinessException be ? be.getErrorCode() : "unknown";
    }
}
