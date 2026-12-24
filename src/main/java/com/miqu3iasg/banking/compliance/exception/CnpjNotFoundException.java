package com.miqu3iasg.banking.compliance.exception;

import com.miqu3iasg.banking.compliance.exception.code.ComplianceFaultCode;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when a CNPJ is not found in the compliance service.
 *
 * <p>Carries the {@link ComplianceFaultCode#CNPJ_NOT_FOUND} fault code (HTTP 404). The message says
 * "Receita Federal", but the lookup is performed against BrasilAPI; the wording is kept for
 * compatibility.
 */
public class CnpjNotFoundException extends BusinessException {

    /**
     * Constructs an exception for the given CNPJ.
     *
     * @param cnpj the CNPJ that was not found
     */
    public CnpjNotFoundException(String cnpj) {
        super(
                "CNPJ not found in Receita Federal: " + cnpj,
                ComplianceFaultCode.CNPJ_NOT_FOUND,
                Map.of("cnpj", cnpj),
                null);
    }
}
