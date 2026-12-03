package com.miqu3iasg.banking.auth.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when a password operation fails.
 *
 * <p>Carries the {@link AuthFaultCode#WEAK_PASSWORD} fault code.
 */
public class PasswordException extends BusinessException {

    /**
     * Constructs a password exception.
     *
     * @param message the error message
     */
    public PasswordException(String message) {
        super(message, AuthFaultCode.WEAK_PASSWORD, Map.of(), null);
    }

    /**
     * Constructs a password exception with a message and fault code.
     *
     * @param message the error message
     * @param faultCode the fault code
     */
    public PasswordException(String message, AuthFaultCode faultCode) {
        super(message, faultCode, Map.of(), null);
    }

    /**
     * Constructs a password exception with a fault code.
     *
     * @param faultCode the fault code
     */
    public PasswordException(AuthFaultCode faultCode) {
        super(faultCode.getDefaultMessage(), faultCode, Map.of(), null);
    }
}
