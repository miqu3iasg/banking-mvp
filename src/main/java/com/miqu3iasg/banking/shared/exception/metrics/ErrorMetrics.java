package com.miqu3iasg.banking.shared.exception.metrics;

import com.miqu3iasg.banking.shared.exception.AccountNumberGenerationException;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import com.miqu3iasg.banking.shared.exception.IdempotencyCacheCorruptException;
import com.miqu3iasg.banking.shared.exception.PurgeInterruptedException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Records application-level error metrics through Micrometer.
 *
 * <p>Increments the {@code banking.errors.total} counter tagged by fault code, HTTP status,
 * exception type, and error class ({@code business}, {@code infrastructure}, {@code unexpected})
 * for every error handled by the global exception handler. Tag cardinality stays bounded because
 * fault codes, statuses and exception types are a finite set.
 */
@Component
public class ErrorMetrics {

    /** Micrometer counter name for every error handled by the global exception handler. */
    private static final String ERRORS = "banking.errors.total";

    /** Tag holding the fault code, or {@link #UNKNOWN} when the exception is not a business one. */
    private static final String TAG_FAULT_CODE = "fault_code";

    /** Tag holding the HTTP status returned to the client. */
    private static final String TAG_HTTP_STATUS = "http_status";

    /** Tag holding the simple class name of the handled exception. */
    private static final String TAG_EXCEPTION_TYPE = "exception_type";

    /** Tag holding one of the three coarse error classes. */
    private static final String TAG_ERROR_CLASS = "error_class";

    /** Error-class tag value for {@link BusinessException} failures. */
    private static final String ERROR_CLASS_BUSINESS = "business";

    /** Error-class tag value for the failures listed in {@link #isInfrastructureException}. */
    private static final String ERROR_CLASS_INFRASTRUCTURE = "infrastructure";

    /** Error-class tag value for anything not classified as business or infrastructure. */
    private static final String ERROR_CLASS_UNEXPECTED = "unexpected";

    /** Fault-code tag value used when the exception is not a {@link BusinessException}. */
    private static final String UNKNOWN = "unknown";

    /** Registry that owns the counters; one counter is reused per distinct tag combination. */
    private final MeterRegistry registry;

    /**
     * Constructs an ErrorMetrics with the given meter registry.
     *
     * @param registryValue the Micrometer registry that owns the counters
     */
    public ErrorMetrics(MeterRegistry registryValue) {
        this.registry = registryValue;
    }

    /**
     * Records one error event, creating the counter for its tag combination on first use.
     *
     * <p>Tags: fault code (or {@code unknown}), HTTP status, exception simple class name, and the
     * coarse error class derived by {@link #extractErrorClass}.
     *
     * @param ex the handled exception, never {@code null}
     * @param httpStatus the HTTP status code returned to the client
     */
    public void recordError(Exception ex, int httpStatus) {
        Counter.builder(ERRORS)
                .description("Total number of errors handled by the global exception handler")
                .tag(TAG_FAULT_CODE, extractFaultCode(ex))
                .tag(TAG_HTTP_STATUS, String.valueOf(httpStatus))
                .tag(TAG_EXCEPTION_TYPE, ex.getClass().getSimpleName())
                .tag(TAG_ERROR_CLASS, extractErrorClass(ex))
                .register(registry)
                .increment();
    }

    /**
     * Extracts the fault code for the tag, falling back to {@link #UNKNOWN} for exceptions that do
     * not carry one.
     *
     * @param ex the handled exception
     * @return the business error code, or {@code unknown}
     */
    private String extractFaultCode(Exception ex) {
        return ex instanceof BusinessException be ? be.getErrorCode() : UNKNOWN;
    }

    /**
     * Classifies the exception into the coarse error-class tag.
     *
     * <p>Business takes precedence over infrastructure, which takes precedence over unexpected.
     *
     * @param ex the handled exception
     * @return the tag value for the error class
     */
    private String extractErrorClass(Exception ex) {
        if (ex instanceof BusinessException) {
            return ERROR_CLASS_BUSINESS;
        }
        if (isInfrastructureException(ex)) {
            return ERROR_CLASS_INFRASTRUCTURE;
        }
        return ERROR_CLASS_UNEXPECTED;
    }

    /**
     * Lists the exception types the global handler treats as infrastructure failures. Must stay in
     * sync with {@link com.miqu3iasg.banking.shared.exception.GlobalExceptionHandler}.
     *
     * @param ex the handled exception
     * @return {@code true} if the exception is one of the known infrastructure failures
     */
    private boolean isInfrastructureException(Exception ex) {
        return ex instanceof AccountNumberGenerationException
                || ex instanceof IdempotencyCacheCorruptException
                || ex instanceof PurgeInterruptedException;
    }
}
