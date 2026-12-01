package com.miqu3iasg.banking.shared.idempotency;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Micrometer metrics for idempotency operations.
 *
 * <p>Records lookup/store timers, hit/miss counters, duplicate-commit counters, purge timers and
 * counters, and error counters tagged by operation type.
 */
@Component
public class IdempotencyMetrics {

    /** The Idempotency Hit. */
    private static final String IDEMPOTENCY_HIT = "banking.idempotency.hit.total";

    /** The Idempotency Stored. */
    private static final String IDEMPOTENCY_STORED = "banking.idempotency.stored.total";

    /** The Idempotency Miss. */
    private static final String IDEMPOTENCY_MISS = "banking.idempotency.miss.total";

    /** The Lookup Duration. */
    private static final String LOOKUP_DURATION = "banking.idempotency.lookup.duration.seconds";

    /** The Store Duration. */
    private static final String STORE_DURATION = "banking.idempotency.store.duration.seconds";

    /** The Errors. */
    private static final String ERRORS = "banking.idempotency.errors.total";

    /** The Idempotency Duplicate Commit. */
    private static final String IDEMPOTENCY_DUPLICATE_COMMIT =
            "banking.idempotency.duplicate_commit.total";

    /** The Purge Duration. */
    private static final String PURGE_DURATION = "banking.idempotency.purge.duration.seconds";

    /** The Purge Deleted. */
    private static final String PURGE_DELETED = "banking.idempotency.purge.deleted.total";

    /** The Purge Batch Deleted. */
    private static final String PURGE_BATCH_DELETED =
            "banking.idempotency.purge.batch.deleted.total";

    /** The Purge Failures. */
    private static final String PURGE_FAILURES = "banking.idempotency.purge.failures.total";

    /** The Purge Capped. */
    private static final String PURGE_CAPPED = "banking.idempotency.purge.capped.total";

    /** The Tag Operation. */
    private static final String TAG_OPERATION = "operation";

    /** The Tag Error Type. */
    private static final String TAG_ERROR_TYPE = "error_type";

    /** The Tag Result. */
    private static final String TAG_RESULT = "result";

    /** The Result Success. */
    private static final String RESULT_SUCCESS = "success";

    /** The Result Failure. */
    private static final String RESULT_FAILURE = "failure";

    /** The Registry. */
    private final MeterRegistry registry;

    /**
     * Constructs IdempotencyMetrics with the given meter registry.
     *
     * @param registry the Micrometer meter registry, never {@code null}
     */
    public IdempotencyMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /**
     * Wraps a lookup operation, records its duration, and increments hit/miss counters based on
     * whether a cached value was found.
     *
     * @param operationType the operation type tag
     * @param hit whether a cached response was found
     * @param operation the lookup operation to time
     * @param <T> the result type
     * @return the result of the operation
     */
    public <T> T timeLookup(String operationType, boolean hit, Supplier<T> operation) {
        Timer timer =
                Timer.builder(LOOKUP_DURATION)
                        .description("Time taken to look up an idempotency key")
                        .tag(TAG_OPERATION, operationType.toLowerCase())
                        .publishPercentileHistogram()
                        .register(registry);

        try {
            T result = timer.record(operation);
            if (hit) {
                recordHit(operationType);
            } else {
                recordMiss(operationType);
            }
            return result;
        } catch (Exception e) {
            recordError(e.getClass().getSimpleName());
            throw e;
        }
    }

    /**
     * Wraps a store operation and records its duration.
     *
     * @param operationType the operation type tag
     * @param operation the store operation to time
     */
    public void timeStore(String operationType, Runnable operation) {
        Timer timer =
                Timer.builder(STORE_DURATION)
                        .description("Time taken to persist an idempotency key")
                        .tag(TAG_OPERATION, operationType.toLowerCase())
                        .register(registry);

        try {
            timer.record(operation);

            recordStored(operationType, RESULT_SUCCESS);

        } catch (Exception e) {
            recordStored(operationType, RESULT_FAILURE);

            recordError(e.getClass().getSimpleName());

            throw e;
        }
    }

    /**
     * Times a purge operation and returns the number of deleted rows.
     *
     * @param purgeLogic the purge logic to time
     * @return the number of deleted rows, or 0 if null
     */
    public int timePurge(Supplier<Integer> purgeLogic) {
        Timer timer =
                Timer.builder(PURGE_DURATION)
                        .description("Total wall-clock time for a full purge job run")
                        .tag(TAG_OPERATION, "purge")
                        .publishPercentileHistogram()
                        .register(registry);

        Integer result = timer.record(purgeLogic);

        return result != null ? result : 0;
    }

    /**
     * Records the total number of deleted rows across all purge batches.
     *
     * @param totalDeleted the number of deleted rows
     */
    public void recordPurgeSuccess(int totalDeleted) {
        Counter.builder(PURGE_DELETED)
                .description("Total number of expired idempotency keys deleted across all batches")
                .tag(TAG_OPERATION, "purge")
                .tag(TAG_RESULT, RESULT_SUCCESS)
                .register(registry)
                .increment(totalDeleted);
    }

    /**
     * Records a purge job failure.
     *
     * @param errorType the exception type name
     */
    public void recordPurgeFailure(String errorType) {
        Counter.builder(PURGE_FAILURES)
                .description("Total number of purge job failures")
                .tag(TAG_OPERATION, "purge")
                .tag(TAG_ERROR_TYPE, errorType)
                .register(registry)
                .increment();
    }

    /**
     * Records the number of deleted rows in a single purge batch.
     *
     * @param batchDeleted the number of deleted rows in this batch
     */
    public void recordPurgeBatch(int batchDeleted) {
        Counter.builder(PURGE_BATCH_DELETED)
                .description("Number of expired idempotency keys deleted in a single batch")
                .tag(TAG_OPERATION, "purge")
                .register(registry)
                .increment(batchDeleted);
    }

    /** Records that the purge job hit the max-batches cap. */
    public void recordPurgeCapped() {
        Counter.builder(PURGE_CAPPED)
                .description("Purge job hit the maxBatches cap, indicating a large backlog")
                .tag(TAG_OPERATION, "purge")
                .register(registry)
                .increment();
    }

    /**
     * Records an idempotency cache hit.
     *
     * @param operationType the operation type tag
     */
    void recordHit(String operationType) {
        Counter.builder(IDEMPOTENCY_HIT)
                .description("Total number of idempotency cache hits")
                .tag(TAG_OPERATION, operationType.toLowerCase())
                .register(registry)
                .increment();
    }

    /**
     * Records an idempotency cache miss.
     *
     * @param operationType the operation type tag
     */
    void recordMiss(String operationType) {
        Counter.builder(IDEMPOTENCY_MISS)
                .description("Total number of idempotency cache misses")
                .tag(TAG_OPERATION, operationType.toLowerCase())
                .register(registry)
                .increment();
    }

    /**
     * Records that an idempotency key was persisted.
     *
     * @param operationType the operation type tag
     * @param result {@code success} or {@code failure}
     */
    void recordStored(String operationType, String result) {
        Counter.builder(IDEMPOTENCY_STORED)
                .description("Total number of idempotency keys persisted")
                .tag(TAG_OPERATION, operationType.toLowerCase())
                .tag(TAG_RESULT, result)
                .register(registry)
                .increment();
    }

    /**
     * Records an idempotency operation error.
     *
     * @param errorType the exception type name
     */
    void recordError(String errorType) {
        Counter.builder(ERRORS)
                .description("Total number of idempotency operation errors")
                .tag(TAG_ERROR_TYPE, errorType)
                .register(registry)
                .increment();
    }

    /**
     * Records a duplicate commit for the same idempotency key.
     *
     * @param operationType the operation type tag
     */
    void recordDuplicateCommit(String operationType) {
        Counter.builder(IDEMPOTENCY_DUPLICATE_COMMIT)
                .description("Concurrent writes for the same idempotency key, safely ignored")
                .tag(TAG_OPERATION, operationType.toLowerCase())
                .register(registry)
                .increment();
    }
}
