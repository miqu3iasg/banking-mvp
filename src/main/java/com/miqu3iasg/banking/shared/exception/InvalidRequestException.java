package com.miqu3iasg.banking.shared.exception;

import java.util.Collections;

/**
 * Thrown when a request is invalid for a specific fault code.
 *
 * <p>Carries the supplied {@link FaultCode} and no additional context.
 */
public class InvalidRequestException extends BusinessException {

    /**
     * Constructs an exception with a message and fault code.
     *
     * @param message the human-readable error message
     * @param faultCode the fault code carrying the error identifier and HTTP status
     */
    public InvalidRequestException(String message, FaultCode faultCode) {
        super(message, faultCode, Collections.emptyMap(), null);
    }

    /**
     * Constructs an exception from a fault code using its default message.
     *
     * @param faultCode the fault code carrying the error identifier and HTTP status
     */
    public InvalidRequestException(FaultCode faultCode) {
        super(faultCode.getDefaultMessage(), faultCode, Collections.emptyMap(), null);
    }

    /**
     * Constructs an exception with a message, fault code, and cause.
     *
     * @param message the human-readable error message
     * @param faultCode the fault code carrying the error identifier and HTTP status
     * @param cause the underlying cause, or {@code null}
     */
    public InvalidRequestException(String message, FaultCode faultCode, Throwable cause) {
        super(message, faultCode, Collections.emptyMap(), cause);
    }
}
