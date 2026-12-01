package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when a PIX charge is not found.
 *
 * <p>Carries the {@link PixFaultCode#PIX_CHARGE_NOT_FOUND} fault code.
 */
public class PixChargeNotFoundException extends BusinessException {

    /**
     * Constructs an exception for the given txid.
     *
     * @param txid the PIX transaction ID that was not found
     */
    public PixChargeNotFoundException(String txid) {
        super(
                String.format("Pix charge with txid %s not found", txid),
                PixFaultCode.PIX_CHARGE_NOT_FOUND,
                Map.of("txid", txid),
                null);
    }
}
