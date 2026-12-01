package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.pix.domain.PixChargeStatus;
import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when an invalid state transition is attempted on a PIX charge.
 *
 * <p>Carries the {@link PixFaultCode#INVALID_PIX_STATE_TRANSITION} fault code.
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
