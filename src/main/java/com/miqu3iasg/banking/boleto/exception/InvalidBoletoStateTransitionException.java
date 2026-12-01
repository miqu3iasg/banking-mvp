package com.miqu3iasg.banking.boleto.exception;

import com.miqu3iasg.banking.boleto.domain.BoletoStatus;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when an invalid state transition is attempted on a boleto.
 *
 * <p>Carries the {@link BoletoFaultCode#INVALID_BOLETO_STATE_TRANSITION} fault code.
 */
public class InvalidBoletoStateTransitionException extends BusinessException {

    /**
     * Constructs an exception for an invalid state transition.
     *
     * @param chargeId the boleto charge ID
     * @param current the current status
     * @param target the target status
     */
    public InvalidBoletoStateTransitionException(
            String chargeId, BoletoStatus current, BoletoStatus target) {
        super(
                "Invalid boleto state transition from %s to %s for chargeId=%s"
                        .formatted(current, target, chargeId),
                BoletoFaultCode.INVALID_BOLETO_STATE_TRANSITION,
                Map.of(
                        "chargeId", chargeId,
                        "currentStatus", current,
                        "targetStatus", target),
                null);
    }
}
