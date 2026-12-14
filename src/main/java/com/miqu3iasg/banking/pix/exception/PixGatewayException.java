package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when the Efí PIX gateway is unavailable or returns an error.
 *
 * <p>Carries {@link PixFaultCode#PIX_GATEWAY_UNAVAILABLE} (HTTP 503) and stores the supplied detail
 * string under the {@code detail} key of the fault context. The base class of {@link
 * PixAuthenticationException}.
 */
public class PixGatewayException extends BusinessException {

    /**
     * Constructs an exception with a detail message.
     *
     * @param detail the detail message
     */
    public PixGatewayException(String detail) {
        super(
                PixFaultCode.PIX_GATEWAY_UNAVAILABLE.getDefaultMessage(),
                PixFaultCode.PIX_GATEWAY_UNAVAILABLE,
                Map.of("detail", detail),
                null);
    }

    /**
     * Constructs an exception with a detail message and cause.
     *
     * @param detail the detail message
     * @param cause the underlying cause, or {@code null}
     */
    public PixGatewayException(String detail, Throwable cause) {
        super(
                PixFaultCode.PIX_GATEWAY_UNAVAILABLE.getDefaultMessage(),
                PixFaultCode.PIX_GATEWAY_UNAVAILABLE,
                Map.of("detail", detail),
                cause);
    }
}
