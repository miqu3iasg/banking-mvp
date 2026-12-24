package com.miqu3iasg.banking.shared.exception;

import java.time.Instant;
import java.util.Map;

/**
 * Standard error response body returned by {@link GlobalExceptionHandler}.
 *
 * <p>Contains the machine-readable error code, human-readable message, HTTP status code, timestamp,
 * and optional context map. Implemented as a record for immutability and concise data transfer.
 *
 * @param code the machine-readable error code
 * @param message the human-readable error message
 * @param status the HTTP status code
 * @param timestamp the instant the error occurred
 * @param context additional context key-value pairs
 */
public record ErrorResponse(
        String code, String message, int status, Instant timestamp, Map<String, Object> context) {

    /**
     * Creates an {@link ErrorResponse} from a {@link BusinessException}.
     *
     * <p>The timestamp and context come from the exception, so they reflect when the failure was
     * created, not when the response was rendered.
     *
     * @param ex the business exception, never {@code null}
     * @return a new {@link ErrorResponse} instance
     */
    public static ErrorResponse from(BusinessException ex) {
        return new ErrorResponse(
                ex.getFaultCode().getCode(),
                ex.getMessage(),
                ex.getHttpStatus(),
                ex.getTimestamp(),
                ex.getContext());
    }

    /**
     * Creates an {@link ErrorResponse} without context.
     *
     * @param code the machine-readable error code
     * @param message the human-readable error message
     * @param status the HTTP status code
     * @return a new {@link ErrorResponse} instance
     */
    public static ErrorResponse of(String code, String message, int status) {
        return new ErrorResponse(code, message, status, Instant.now(), Map.of());
    }

    /**
     * Creates an {@link ErrorResponse} with context.
     *
     * @param code the machine-readable error code
     * @param message the human-readable error message
     * @param status the HTTP status code
     * @param context additional context key-value pairs, never {@code null}
     * @return a new {@link ErrorResponse} instance
     */
    public static ErrorResponse of(
            String code, String message, int status, Map<String, Object> context) {
        return new ErrorResponse(code, message, status, Instant.now(), context);
    }
}
