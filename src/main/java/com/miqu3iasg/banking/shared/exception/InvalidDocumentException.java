package com.miqu3iasg.banking.shared.exception;

import com.miqu3iasg.banking.account.exception.CustomerFaultCode;
import java.util.Collections;

/**
 * Thrown when a customer document (CPF/CNPJ) is invalid or malformed.
 *
 * <p>Carries the {@link CustomerFaultCode#CUSTOMER_INVALID_DOCUMENT} fault code.
 */
public class InvalidDocumentException extends BusinessException {

    /**
     * Constructs an exception with a message and cause.
     *
     * @param message the human-readable error message
     * @param cause the underlying cause, or {@code null}
     */
    public InvalidDocumentException(String message, Throwable cause) {
        super(message, CustomerFaultCode.CUSTOMER_INVALID_DOCUMENT, Collections.emptyMap(), cause);
    }

    /**
     * Constructs an exception with a message and no cause.
     *
     * @param message the human-readable error message
     */
    public InvalidDocumentException(String message) {
        super(message, CustomerFaultCode.CUSTOMER_INVALID_DOCUMENT, Collections.emptyMap(), null);
    }
}
