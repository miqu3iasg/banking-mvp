package com.miqu3iasg.banking.compliance.exception;

import com.miqu3iasg.banking.compliance.exception.code.ComplianceFaultCode;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when the compliance service is unavailable.
 *
 * <p>Carries the {@link ComplianceFaultCode#COMPLIANCE_SERVICE_UNAVAILABLE} fault code.
 */
public class ComplianceServiceUnavailableException extends BusinessException {

    /**
     * Constructs an exception with the given message.
     *
     * @param message the error message
     */
    public ComplianceServiceUnavailableException(String message) {
        super(message, ComplianceFaultCode.COMPLIANCE_SERVICE_UNAVAILABLE, Map.of(), null);
    }

    /**
     * Constructs an exception with the given message and cause.
     *
     * @param message the error message
     * @param cause the underlying cause, or {@code null}
     */
    public ComplianceServiceUnavailableException(String message, Throwable cause) {
        super(message, ComplianceFaultCode.COMPLIANCE_SERVICE_UNAVAILABLE, Map.of(), cause);
    }
}
