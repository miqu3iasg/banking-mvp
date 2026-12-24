package com.miqu3iasg.banking.compliance.gateway;

import com.miqu3iasg.banking.compliance.gateway.dto.BrasilApiCnpjResponse;

/**
 * Gateway interface for compliance operations (CPF/CNPJ validation via BrasilAPI).
 *
 * <p>Implemented by {@link BrasilApiComplianceGateway}. Implementations are synchronous and throw a
 * {@code BusinessException} subtype on failure rather than returning an empty result.
 */
public interface ComplianceGateway {

    /**
     * Fetches CNPJ data from the compliance service.
     *
     * @param cnpj the CNPJ to look up, sanitised to digits
     * @return the CNPJ response, never {@code null}
     * @throws com.miqu3iasg.banking.compliance.exception.CnpjNotFoundException if no such CNPJ
     *     exists
     * @throws com.miqu3iasg.banking.compliance.exception.ComplianceServiceUnavailableException if
     *     the upstream service fails
     */
    BrasilApiCnpjResponse fetchCnpj(String cnpj);
}
