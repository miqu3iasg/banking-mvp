package com.miqu3iasg.banking.compliance.gateway;

import com.miqu3iasg.banking.compliance.gateway.dto.BrasilApiCnpjResponse;

/** Gateway interface for compliance operations (CPF/CNPJ validation via BrasilAPI). */
public interface ComplianceGateway {

    /**
     * Fetches CNPJ data from the compliance service.
     *
     * @param cnpj the CNPJ to look up
     * @return the CNPJ response
     */
    BrasilApiCnpjResponse fetchCnpj(String cnpj);
}
