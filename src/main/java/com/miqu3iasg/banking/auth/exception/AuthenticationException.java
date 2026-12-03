package com.miqu3iasg.banking.auth.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when authentication fails.
 *
 * <p>Carries the {@link AuthFaultCode#INVALID_CREDENTIALS} fault code.
 */
public class AuthenticationException extends BusinessException {

    /**
     * Constructs an authentication exception.
     *
     * @param message the error message
     */
    public AuthenticationException(String message) {
        super(message, AuthFaultCode.INVALID_CREDENTIALS, Map.of(), null);
    }

    /**
     * Constructs an authentication exception with a fault code.
     *
     * @param faultCode the fault code
     */
    public AuthenticationException(AuthFaultCode faultCode) {
        super(faultCode.getDefaultMessage(), faultCode, Map.of(), null);
    }
}
