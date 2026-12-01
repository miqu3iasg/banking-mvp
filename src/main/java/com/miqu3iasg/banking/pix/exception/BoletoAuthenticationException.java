package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.boleto.exception.BoletoGatewayException;

/**
 * Thrown when authentication with the Efí Boleto gateway fails.
 *
 * <p>Extends {@link BoletoGatewayException} from the boleto module.
 */
public class BoletoAuthenticationException extends BoletoGatewayException {

    /**
     * Constructs an exception with the given message.
     *
     * @param message the error message
     */
    public BoletoAuthenticationException(String message) {
        super(message);
    }
}
