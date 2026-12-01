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
 * <p>Increments a {@code banking.errors.total} counter tagged by fault code, HTTP status, exception
 * type, and error class (business, infrastructure, unexpected) for every error handled by the
 * global exception handler.
 */
@Component
public class ErrorMetrics {

    /** The Errors. */
    private static final String ERRORS = "banking.errors.total";

    /** The Tag Fault Code. */
    private static final String TAG_FAULT_CODE = "fault_code";

    /** The Tag Status. */
    private static final String TAG_HTTP_STATUS = "http_status";

    /** The Tag Exception Type. */
    private static final String TAG_EXCEPTION_TYPE = "exception_type";

    /** The Tag Error Class. */
    private static final String TAG_ERROR_CLASS = "error_class";

    /** The Error Class Business. */
    private static final String ERROR_CLASS_BUSINESS = "business";

    /** The Error Class Infrastructure. */
    private static final String ERROR_CLASS_INFRASTRUCTURE = "infrastructure";

    /** The Error Class Unexpected. */
    private static final String ERROR_CLASS_UNEXPECTED = "unexpected";

    /** The Unknown. */
    private static final String UNKNOWN = "unknown";

    /** The Registry. */
    private final MeterRegistry registry;

    /**
     * Constructs an ErrorMetrics with the given meter registry.
     *
     * @param registry the Micrometer meter registry, never {@code null}
     */
    public ErrorMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /**
     * Records an error event with the given exception and HTTP status.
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

    private String extractFaultCode(Exception ex) {
        return ex instanceof BusinessException be ? be.getErrorCode() : UNKNOWN;
    }

    private String extractErrorClass(Exception ex) {
        if (ex instanceof BusinessException) {
            return ERROR_CLASS_BUSINESS;
        }
        if (isInfrastructureException(ex)) {
            return ERROR_CLASS_INFRASTRUCTURE;
        }
        return ERROR_CLASS_UNEXPECTED;
    }

    private boolean isInfrastructureException(Exception ex) {
        return ex instanceof AccountNumberGenerationException
                || ex instanceof IdempotencyCacheCorruptException
                || ex instanceof PurgeInterruptedException;
    }
}
