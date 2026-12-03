package com.miqu3iasg.banking.pix.exception;

/**
 * Thrown when authentication with the Efí PIX gateway fails.
 *
 * <p>Extends {@link PixGatewayException} and carries the {@link
 * PixFaultCode#PIX_GATEWAY_UNAVAILABLE} fault code.
 */
public class PixAuthenticationException extends PixGatewayException {

    /**
     * Constructs an exception with the given message.
     *
     * @param message the error message
     */
    public PixAuthenticationException(String message) {
        super(message);
    }
}
