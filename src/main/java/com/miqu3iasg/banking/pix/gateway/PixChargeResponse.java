package com.miqu3iasg.banking.pix.gateway;

import com.miqu3iasg.banking.pix.domain.PixCharge;

/**
 * Response from the provider for a PIX charge query.
 *
 * @param txid the PIX transaction ID
 * @param status the charge status
 * @param copyPaste the PIX Copia e Cola string
 */
public record PixChargeResponse(String txid, String status, String copyPaste) {

    /**
     * Creates a response from a {@link PixCharge} entity.
     *
     * @param charge the PIX charge entity, never {@code null}
     * @return a new {@link PixChargeResponse}
     */
    public static PixChargeResponse from(PixCharge charge) {
        return new PixChargeResponse(
                charge.getTxid(), charge.getStatus().name(), charge.getCopyPaste());
    }
}
