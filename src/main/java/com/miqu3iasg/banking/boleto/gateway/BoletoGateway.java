package com.miqu3iasg.banking.boleto.gateway;

/** Gateway interface for Efí Bank boleto operations. */
public interface BoletoGateway {

    /**
     * Issues a boleto at the provider.
     *
     * @param request the issuance request, never {@code null}
     * @return the issuance response
     */
    BoletoIssuanceResponse issue(BoletoIssuanceRequest request);

    /**
     * Retrieves the charge status from the provider.
     *
     * @param chargeId the provider charge ID
     * @return the status string
     */
    String getChargeStatus(long chargeId);
}
