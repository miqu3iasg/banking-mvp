package com.miqu3iasg.banking.pix.exception;

/**
 * Signals a rejected OAuth authentication against the Efí PIX gateway (HTTP 401).
 *
 * <p>{@code EfiPixGateway} throws it for the charge creation, lookup and cancellation calls after
 * evicting the cached access token, so the next attempt acquires a fresh one. The shared retry
 * infrastructure treats the type as retryable ({@code efiPixRetryTemplate} and {@code
 * TransientExceptionClassifier}).
 *
 * <p>Extends {@link PixGatewayException} and therefore carries {@link
 * PixFaultCode#PIX_GATEWAY_UNAVAILABLE} (HTTP 503), not a distinct authentication code.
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
