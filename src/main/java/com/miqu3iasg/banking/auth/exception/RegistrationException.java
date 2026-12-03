package com.miqu3iasg.banking.auth.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when user registration fails.
 *
 * <p>Carries the {@link AuthFaultCode#USER_ALREADY_EXISTS} fault code.
 */
public class RegistrationException extends BusinessException {

    /**
     * Constructs a registration exception.
     *
     * @param message the error message
     */
    public RegistrationException(String message) {
        super(message, AuthFaultCode.USER_ALREADY_EXISTS, Map.of(), null);
    }

    /**
     * Constructs a registration exception with a message and fault code.
     *
     * @param message the error message
     * @param faultCode the fault code
     */
    public RegistrationException(String message, AuthFaultCode faultCode) {
        super(message, faultCode, Map.of(), null);
    }

    /**
     * Constructs a registration exception with a fault code.
     *
     * @param faultCode the fault code
     */
    public RegistrationException(AuthFaultCode faultCode) {
        super(faultCode.getDefaultMessage(), faultCode, Map.of(), null);
    }
}
