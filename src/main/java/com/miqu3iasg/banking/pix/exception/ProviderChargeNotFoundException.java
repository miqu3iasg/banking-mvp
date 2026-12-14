package com.miqu3iasg.banking.pix.exception;

/**
 * Represents a charge that is absent at Efí Bank during a provider lookup.
 *
 * <p>No production code currently throws it: {@code EfiPixGateway#getCharge} converts HTTP 404 and
 * the {@code cobranca_nao_encontrada} body into an empty {@code Optional}, and keeps this type only
 * as the {@code onErrorResume} target. It extends {@code RuntimeException}, not {@code
 * BusinessException}, so it carries no fault code.
 */
public class ProviderChargeNotFoundException extends RuntimeException {

    /**
     * Constructs an exception for the given txid.
     *
     * @param txid the PIX transaction ID
     */
    public ProviderChargeNotFoundException(String txid) {
        super("Charge not found at Efí Bank: " + txid);
    }
}
