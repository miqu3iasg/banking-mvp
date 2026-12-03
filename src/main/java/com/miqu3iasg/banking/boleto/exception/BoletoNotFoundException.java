package com.miqu3iasg.banking.boleto.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;
import java.util.UUID;

/**
 * Thrown when a boleto is not found.
 *
 * <p>Carries the {@link BoletoFaultCode#BOLETO_NOT_FOUND} fault code.
 */
public class BoletoNotFoundException extends BusinessException {

    /**
     * Constructs an exception for the given boleto ID.
     *
     * @param boletoId the boleto identifier that was not found
     */
    public BoletoNotFoundException(UUID boletoId) {
        super(
                "Boleto not found: " + boletoId,
                BoletoFaultCode.BOLETO_NOT_FOUND,
                Map.of("boletoId", boletoId),
                null);
    }

    /**
     * Constructs an exception for the given provider charge ID.
     *
     * @param providerChargeId the provider charge ID that was not found
     */
    public BoletoNotFoundException(long providerChargeId) {
        super(
                "Boleto not found for providerChargeId: " + providerChargeId,
                BoletoFaultCode.BOLETO_NOT_FOUND,
                Map.of("providerChargeId", providerChargeId),
                null);
    }
}
