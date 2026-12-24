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
 * <p>Records completion and failure counters, an end-to-end duration timer with SLA buckets, an
 * amount distribution summary, lock-retry counters and error counters.
 *
 * <p>Two meters are declared but never recorded: {@code
 * banking.transactions.idempotency.hits.total} (no caller of {@link #recordIdempotencyHit}) and
 * {@code banking.transactions.pending.gauge} (no caller of {@link
 * #registerPendingTransactionsGauge}), so neither appears in a running system.
 */
@Component
public class TransactionMetrics implements RetryMetrics {

    /** Counter of successful operations, tagged by type, currency and result. */
    private static final String TRANSACTIONS_COMPLETED = "banking.transactions.completed.total";

    /** Counter of failed operations, tagged by type, currency and result. */
    private static final String TRANSACTIONS_FAILED = "banking.transactions.failed.total";

    /** Counter of idempotency cache hits; declared but never recorded. */
    private static final String IDEMPOTENCY_HITS = "banking.transactions.idempotency.hits.total";

    /** End-to-end duration of a transaction operation. */
    private static final String TRANSACTION_DURATION = "banking.transactions.duration.seconds";

    /** Distribution summary of transaction amounts, in major currency units. */
    private static final String TRANSACTION_AMOUNT = "banking.transactions.amount";

    /** Gauge of pending transactions; declared but never registered. */
    private static final String PENDING_TRANSACTIONS = "banking.transactions.pending.gauge";

    /** Counter of operation errors, tagged by business error code or {@code unknown}. */
    private static final String ERRORS = "banking.transactions.errors.total";

    /** Counter of optimistic-lock retries, tagged by action and attempt number. */
    private static final String LOCK_RETRIES = "banking.transactions.lock.retries.total";

    /** Tag for the transaction type or operation type. */
    private static final String TAG_TYPE = "type";

    /** Tag for the outcome ({@code success} or {@code failure}). */
    private static final String TAG_RESULT = "result";

    /** Tag for the business error code, or {@code unknown}. */
    private static final String TAG_ERROR_CODE = "error_code";

    /** Tag for the upper-cased ISO 4217 currency code. */
    private static final String TAG_CURRENCY = "currency";

    /** Tag for the lock-retry action. */
    private static final String TAG_ACTION = "action";

    /** Tag for the 1-based retry attempt number. */
    private static final String TAG_RETRY_ATTEMPT = "retry_attempt";

    /** Result tag value for a successful operation. */
    private static final String RESULT_SUCCESS = "success";

    /** Result tag value for a failed operation. */
    private static final String RESULT_FAILURE = "failure";

    /** Registry that owns all meters of this component. */
    private final MeterRegistry registry;

    /**
     * Constructs TransactionMetrics with the given meter registry.
     *
     * @param registryValue the Micrometer registry that owns the meters
     */
    public TransactionMetrics(MeterRegistry registryValue) {
        this.registry = registryValue;
    }

    /**
     * Records one optimistic-lock retry attempt.
     *
     * <p>Tags: {@code action} (lower-cased) and {@code retry_attempt} (1-based).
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
     * Times a deposit through {@link #timeTransaction}.
     *
     * @param currency the currency tag, upper-cased before use
     * @param operation the operation to time
     * @param <T> the operation's return type
     * @return the operation's result
     */
    public <T> T timeDeposit(String currency, Supplier<T> operation) {
        return timeTransaction(OperationType.DEPOSIT, currency, operation);
    }

    /**
     * Times a withdrawal through {@link #timeTransaction}.
     *
     * @param currency the currency tag, upper-cased before use
     * @param operation the operation to time
     * @param <T> the operation's return type
     * @return the operation's result
     */
    public <T> T timeWithdrawal(String currency, Supplier<T> operation) {
        return timeTransaction(OperationType.WITHDRAWAL, currency, operation);
    }

    /**
     * Times a transfer through {@link #timeTransaction}.
     *
     * <p>Only the debit leg is timed; the credit leg is created in the same operation.
     *
     * @param currency the currency tag, upper-cased before use
     * @param operation the operation to time
     * @param <T> the operation's return type
     * @return the operation's result
     */
    public <T> T timeTransfer(String currency, Supplier<T> operation) {
        return timeTransaction(OperationType.TRANSFER, currency, operation);
    }

    /**
     * Times a transaction operation end-to-end and records its outcome.
     *
     * <p>The timer publishes a percentile histogram with SLA buckets at 100 ms, 300 ms, 500 ms and
     * 1 s. The measurement covers the idempotency executor too, because {@code
     * IdempotentOperationExecutor#execute} is invoked inside the timed supplier. On success the
     * completed counter is incremented; on failure the failed and error counters are incremented
     * and the exception is rethrown.
     *
     * @param type the operation type tag
     * @param currency the currency tag, upper-cased before use
     * @param operation the operation to time
     * @param <T> the operation's return type
     * @return the operation's result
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
     * Records a transaction amount in the distribution summary.
     *
     * <p>Callers pass {@code BigDecimal.doubleValue()}, so the recorded value is a {@code double}
     * approximation of the stored amount; the balance and ledger keep the exact {@code BigDecimal}.
     *
     * @param type the transaction type tag, for example {@code TRANSFER_DEBIT}
     * @param currency the currency tag, upper-cased before use
     * @param amount the amount in major currency units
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
     * <p>No production code calls this, so the meter never appears; idempotency metrics are
     * recorded by the shared idempotency module instead.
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
     * <p>Never called, so no pending-transactions gauge is published.
     *
     * @param supplier the value supplier
     */
    public void registerPendingTransactionsGauge(Supplier<Number> supplier) {
        Gauge.builder(PENDING_TRANSACTIONS, supplier)
                .description("Current number of transactions in PENDING status")
                .register(registry);
    }

    /**
     * Increments the completed counter for a successful operation.
     *
     * @param type the operation type
     * @param currency the currency tag
     */
    private void recordCompleted(OperationType type, String currency) {
        Counter.builder(TRANSACTIONS_COMPLETED)
                .description("Total number of successfully completed transactions")
                .tag(TAG_TYPE, type.name().toLowerCase())
                .tag(TAG_CURRENCY, currency.toUpperCase())
                .tag(TAG_RESULT, RESULT_SUCCESS)
                .register(registry)
                .increment();
    }

    /**
     * Increments the failed counter for an unsuccessful operation.
     *
     * @param type the operation type
     * @param currency the currency tag
     */
    private void recordFailed(OperationType type, String currency) {
        Counter.builder(TRANSACTIONS_FAILED)
                .description("Total number of failed transactions")
                .tag(TAG_TYPE, type.name().toLowerCase())
                .tag(TAG_CURRENCY, currency.toUpperCase())
                .tag(TAG_RESULT, RESULT_FAILURE)
                .register(registry)
                .increment();
    }

    /**
     * Increments the error counter for a business error code.
     *
     * <p>Package-private for the three transaction services, which record specific codes in
     * addition to the generic counter incremented by {@link #timeTransaction}.
     *
     * @param errorCode the business error code, or a literal such as {@code account_not_found}
     */
    void recordError(String errorCode) {
        Counter.builder(ERRORS)
                .description("Total number of transaction operation errors")
                .tag(TAG_ERROR_CODE, errorCode)
                .register(registry)
                .increment();
    }

    /**
     * Extracts the business error code from an exception.
     *
     * @param e the failure
     * @return the code, or {@code unknown} when it is not a {@link BusinessException}
     */
    private String extractErrorCode(Exception e) {
        return e instanceof BusinessException be ? be.getErrorCode() : "unknown";
    }
}
