package com.miqu3iasg.banking.shared.exception;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import lombok.Getter;

/**
 * Base class for all business exceptions in the banking-mvp domain.
 *
 * <p>Carries a {@link FaultCode}, an HTTP status derived from the fault code, a timestamp captured
 * at construction, and an optional context map.
 *
 * <p>Stack traces are disabled ({@code writableStackTrace = false}): these exceptions represent
 * expected domain rejections, and the fault code, timestamp and context are the diagnostic record.
 *
 * <p>Use the static {@link #of(FaultCode)} and {@link #of(FaultCode, Map)} factory methods for
 * typical construction. Subclasses call the protected constructors with a specific {@link
 * FaultCode}.
 *
 * <p>The context is wrapped with {@link Collections#unmodifiableMap(Map)}, not copied, so later
 * mutations of the caller's map remain visible through {@code getContext()}.
 */
@Getter
public class BusinessException extends RuntimeException {

    /**
     * Fault code supplied at construction; never {@code null}, as validated by {@link
     * #validateFaultCode}.
     */
    private final FaultCode faultCode;

    /** Creation instant from {@link Instant#now()}, fixed for the exception's lifetime. */
    private final Instant timestamp;

    /** Unmodifiable view of the map supplied at construction; never {@code null}. */
    private final Map<String, Object> context;

    /**
     * Constructs a business exception with a message, fault code, and no cause.
     *
     * @param message the human-readable error message
     * @param faultCodeValue the fault code identifying the error and supplying its HTTP status
     */
    protected BusinessException(String message, FaultCode faultCodeValue) {
        this(message, faultCodeValue, Collections.emptyMap(), null);
    }

    /**
     * Constructs a business exception with a message, fault code, and cause.
     *
     * @param message the human-readable error message
     * @param faultCodeValue the fault code identifying the error and supplying its HTTP status
     * @param cause the underlying cause, or {@code null}
     */
    protected BusinessException(String message, FaultCode faultCodeValue, Throwable cause) {
        this(message, faultCodeValue, Collections.emptyMap(), cause);
    }

    /**
     * Constructs a business exception with full context.
     *
     * @param message the human-readable error message
     * @param faultCodeValue the fault code identifying the error and supplying its HTTP status
     * @param contextValue additional entries exposed through {@code getContext()}; wrapped, not
     *     copied, never {@code null}
     * @param cause the underlying cause, or {@code null}
     */
    protected BusinessException(
            String message,
            FaultCode faultCodeValue,
            Map<String, Object> contextValue,
            Throwable cause) {
        super(message, cause, true, false);
        this.faultCode = validateFaultCode(faultCodeValue);
        this.timestamp = Instant.now();
        this.context = Collections.unmodifiableMap(contextValue);
    }

    /**
     * Creates a {@link BusinessException} from a fault code using its default message.
     *
     * @param faultCode the fault code carrying the error identifier and HTTP status
     * @return a new {@link BusinessException} instance
     */
    public static BusinessException of(FaultCode faultCode) {
        return new BusinessException(faultCode.getDefaultMessage(), faultCode);
    }

    /**
     * Creates a {@link BusinessException} from a fault code and context map.
     *
     * @param faultCode the fault code carrying the error identifier and HTTP status
     * @param context additional context key-value pairs, never {@code null}
     * @return a new {@link BusinessException} instance
     */
    public static BusinessException of(FaultCode faultCode, Map<String, Object> context) {
        return new BusinessException(faultCode.getDefaultMessage(), faultCode, context, null);
    }

    /**
     * Creates a {@link BusinessException} with a custom message, fault code, and context.
     *
     * @param message the human-readable error message
     * @param faultCode the fault code carrying the error identifier and HTTP status
     * @param context additional context key-value pairs, never {@code null}
     * @return a new {@link BusinessException} instance
     */
    public static BusinessException of(
            String message, FaultCode faultCode, Map<String, Object> context) {
        return new BusinessException(message, faultCode, context, null);
    }

    /**
     * Creates a {@link BusinessException} wrapping a throwable cause.
     *
     * @param faultCode the fault code carrying the error identifier and HTTP status
     * @param cause the underlying cause, never {@code null}
     * @return a new {@link BusinessException} instance
     */
    public static BusinessException wrapping(FaultCode faultCode, Throwable cause) {
        return new BusinessException(
                faultCode.getDefaultMessage(), faultCode, Collections.emptyMap(), cause);
    }

    /**
     * Returns the HTTP status code associated with this exception's fault code.
     *
     * @return the HTTP status code
     */
    public int getHttpStatus() {
        return faultCode.getHttpStatus();
    }

    /**
     * Validates that the fault code is not {@code null}.
     *
     * @param faultCode the fault code to validate
     * @return the validated fault code
     * @throws IllegalArgumentException if faultCode is {@code null}
     */
    private static FaultCode validateFaultCode(FaultCode faultCode) {
        if (faultCode == null) {
            throw new IllegalArgumentException("faultCode must not be null");
        }
        return faultCode;
    }

    /**
     * Returns the machine-readable error code from the fault code.
     *
     * @return the error code in {@code BANKING_<DOM>_<SEQ>} format
     */
    public String getErrorCode() {
        return faultCode.getCode();
    }

    @Override
    public String toString() {
        return String.format(
                "%s[code=%s, httpStatus=%d, timestamp=%s, message=%s, context=%s]",
                getClass().getSimpleName(),
                faultCode.getCode(),
                faultCode.getHttpStatus(),
                timestamp,
                getMessage(),
                context);
    }
}
