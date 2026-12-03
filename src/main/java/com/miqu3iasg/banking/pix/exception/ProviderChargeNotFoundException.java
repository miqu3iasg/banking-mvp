package com.miqu3iasg.banking.pix.exception;

/** Thrown when a charge is not found at Efí Bank. */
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
