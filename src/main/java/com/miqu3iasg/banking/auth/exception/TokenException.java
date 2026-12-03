package com.miqu3iasg.banking.auth.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when a token is invalid or expired.
 *
 * <p>Carries the {@link AuthFaultCode#TOKEN_INVALID} or {@link AuthFaultCode#TOKEN_EXPIRED} fault
 * code.
 */
public class TokenException extends BusinessException {

    /**
     * Constructs a token exception.
     *
     * @param message the error message
     * @param faultCode the fault code
     */
    public TokenException(String message, AuthFaultCode faultCode) {
        super(message, faultCode, Map.of(), null);
    }

    /**
     * Constructs a token exception with a fault code.
     *
     * @param faultCode the fault code
     */
    public TokenException(AuthFaultCode faultCode) {
        super(faultCode.getDefaultMessage(), faultCode, Map.of(), null);
    }

    /**
     * Constructs a token exception with a fault code and cause.
     *
     * @param faultCode the fault code
     * @param cause the underlying cause, or {@code null}
     */
    public TokenException(AuthFaultCode faultCode, Throwable cause) {
        super(faultCode.getDefaultMessage(), faultCode, Map.of(), cause);
    }
}
