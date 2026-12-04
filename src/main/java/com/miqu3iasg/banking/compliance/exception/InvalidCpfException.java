package com.miqu3iasg.banking.compliance.exception;

import com.miqu3iasg.banking.compliance.exception.code.ComplianceFaultCode;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when a CPF document number is invalid.
 *
 * <p>Carries the {@link ComplianceFaultCode#INVALID_CPF} fault code (HTTP 400). The validator also
 * uses this exception for blank input, unsupported lengths, and digit sequences with a single
 * repeated character, so the reason varies even though the code does not.
 */
public class InvalidCpfException extends BusinessException {

    /**
     * Constructs an exception for an invalid CPF.
     *
     * @param cpf the invalid CPF
     */
    public InvalidCpfException(String cpf) {
        super(
                "Invalid CPF: check digits do not match.",
                ComplianceFaultCode.INVALID_CPF,
                Map.of("cpf", cpf),
                null);
    }

    /**
     * Constructs an exception for an invalid CPF with a reason.
     *
     * @param cpf the invalid CPF
     * @param reason the reason for invalidity
     */
    public InvalidCpfException(String cpf, String reason) {
        super(
                "Invalid CPF: " + reason,
                ComplianceFaultCode.INVALID_CPF,
                Map.of("cpf", cpf, "reason", reason),
                null);
    }
}
