package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.boleto.exception.BoletoGatewayException;

/**
 * Signals that authentication with the Efí Boleto gateway failed.
 *
 * <p>Despite living in {@code pix.exception}, the class belongs to the boleto integration: {@code
 * EfiBoletoGateway} throws it when a boleto request is rejected with HTTP 401 after evicting the
 * cached OAuth token. The shared retry infrastructure ({@code RetryConfig}'s boleto template and
 * {@code TransientExceptionClassifier}) treats it as retryable.
 *
 * <p>It extends {@link BoletoGatewayException}, a plain {@code RuntimeException} with no fault
 * code, so it is not mapped by the global exception handler.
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
