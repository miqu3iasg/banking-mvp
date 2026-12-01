package com.miqu3iasg.banking.auth.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when MFA (multi-factor authentication) fails.
 *
 * <p>Carries the {@link AuthFaultCode#MFA_INVALID} fault code.
 */
public class MfaException extends BusinessException {

    /**
     * Constructs an MFA exception with a fault code.
     *
     * @param faultCode the fault code
     */
    public MfaException(AuthFaultCode faultCode) {
        super(faultCode.getDefaultMessage(), faultCode, Map.of(), null);
    }

    /**
     * Constructs an MFA exception with a message.
     *
     * @param message the error message
     */
    public MfaException(String message) {
        super(message, AuthFaultCode.MFA_INVALID, Map.of(), null);
    }
}
