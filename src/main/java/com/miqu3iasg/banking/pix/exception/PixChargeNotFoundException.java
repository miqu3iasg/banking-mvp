package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when a PIX charge cannot be returned or acted on.
 *
 * <p>Carries {@link PixFaultCode#PIX_CHARGE_NOT_FOUND} (HTTP 404) and the txid as fault detail.
 * {@code PixService} also throws it when the charge exists but belongs to another user, so the API
 * does not distinguish absence from denial.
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
