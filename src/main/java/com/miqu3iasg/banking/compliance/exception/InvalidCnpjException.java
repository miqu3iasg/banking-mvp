package com.miqu3iasg.banking.compliance.exception;

import com.miqu3iasg.banking.compliance.exception.code.ComplianceFaultCode;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when a CNPJ document number is invalid.
 *
 * <p>Carries the {@link ComplianceFaultCode#INVALID_CNPJ} fault code (HTTP 400). Only values with
 * exactly fourteen digits reach CNPJ validation; other lengths are reported as {@link
 * InvalidCpfException}.
 */
public class InvalidCnpjException extends BusinessException {

    /**
     * Constructs an exception for an invalid CNPJ.
     *
     * @param cnpj the invalid CNPJ
     */
    public InvalidCnpjException(String cnpj) {
        super(
                "Invalid CNPJ: check digits do not match.",
                ComplianceFaultCode.INVALID_CNPJ,
                Map.of("cnpj", cnpj),
                null);
    }

    /**
     * Constructs an exception for an invalid CNPJ with a reason.
     *
     * @param cnpj the invalid CNPJ
     * @param reason the reason for invalidity
     */
    public InvalidCnpjException(String cnpj, String reason) {
        super(
                "Invalid CNPJ: " + reason,
                ComplianceFaultCode.INVALID_CNPJ,
                Map.of("cnpj", cnpj, "reason", reason),
                null);
    }
}
