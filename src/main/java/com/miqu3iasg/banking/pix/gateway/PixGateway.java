package com.miqu3iasg.banking.pix.gateway;

import java.util.Optional;

/**
 * Gateway interface for Efí PIX operations.
 *
 * <p>Concrete implementations are in the same package (e.g. {@link
 * com.miqu3iasg.banking.pix.gateway.EfiPixGateway}).
 */
public interface PixGateway {

    /**
     * Creates a PIX charge at the provider.
     *
     * @param request the charge creation request, never {@code null}
     * @return the creation response
     */
    PixChargeCreationResponse createCharge(PixChargeRequest request);

    /**
     * Retrieves a charge by its transaction ID (txid).
     *
     * @param txid the PIX transaction ID
     * @return the charge response, or empty if not found
     */
    Optional<PixChargeResponse> getCharge(String txid);

    /**
     * Cancels a pending charge.
     *
     * @param txid the PIX transaction ID, never blank
     */
    void cancelCharge(String txid);
}
