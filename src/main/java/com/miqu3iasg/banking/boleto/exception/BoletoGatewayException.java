package com.miqu3iasg.banking.boleto.exception;

/** Thrown when the Efí Bank boleto gateway is unavailable or returns an error. */
public class BoletoGatewayException extends RuntimeException {

    /**
     * Constructs an exception with the given message.
     *
     * @param message the error message
     */
    public BoletoGatewayException(String message) {
        super(message);
    }

    /**
     * Constructs an exception with the given message and cause.
     *
     * @param message the error message
     * @param cause the underlying cause, or {@code null}
     */
    public BoletoGatewayException(String message, Throwable cause) {
        super(message, cause);
    }
}
