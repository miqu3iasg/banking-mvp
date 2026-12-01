package com.miqu3iasg.banking.auth.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when an API key operation fails.
 *
 * <p>Carries the {@link AuthFaultCode#API_KEY_INVALID} or {@link AuthFaultCode#API_KEY_NOT_FOUND}
 * fault code.
 */
public class ApiKeyException extends BusinessException {

    /**
     * Constructs an API key exception.
     *
     * @param message the error message
     * @param faultCode the fault code
     */
    public ApiKeyException(String message, AuthFaultCode faultCode) {
        super(message, faultCode, Map.of(), null);
    }

    /**
     * Constructs an API key exception with a fault code.
     *
     * @param faultCode the fault code
     */
    public ApiKeyException(AuthFaultCode faultCode) {
        super(faultCode.getDefaultMessage(), faultCode, Map.of(), null);
    }
}
