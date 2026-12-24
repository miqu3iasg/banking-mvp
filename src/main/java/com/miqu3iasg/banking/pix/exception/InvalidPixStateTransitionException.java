package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.pix.domain.PixChargeStatus;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when a PIX charge transition is not allowed by the status matrix.
 *
 * <p>Carries {@link PixFaultCode#INVALID_PIX_STATE_TRANSITION} (HTTP 422) and exposes {@code txid},
 * {@code currentStatus} and {@code targetStatus} as fault details. Raised only by {@code
 * PixCharge#markAsPaid}, {@code PixCharge#cancel} and {@code PixCharge#expire}.
 */
public class InvalidPixStateTransitionException extends BusinessException {

    /**
     * Constructs an exception for an invalid state transition.
     *
     * @param txid the PIX transaction ID
     * @param current the current status
     * @param target the target status
     */
    public InvalidPixStateTransitionException(
            String txid, PixChargeStatus current, PixChargeStatus target) {
        super(
                PixFaultCode.INVALID_PIX_STATE_TRANSITION.getDefaultMessage(),
                PixFaultCode.INVALID_PIX_STATE_TRANSITION,
                Map.of(
                        "txid", txid,
                        "currentStatus", current.name(),
                        "targetStatus", target.name()),
                null);
    }
}
