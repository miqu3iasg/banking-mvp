package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when a PIX key is not found.
 *
 * <p>Carries the {@link PixFaultCode#PIX_KEY_NOT_FOUND} fault code.
 */
public class PixKeyNotFoundException extends BusinessException {

    /**
     * Constructs an exception for the given key value.
     *
     * @param keyValue the PIX key value that was not found
     */
    public PixKeyNotFoundException(String keyValue) {
        super(
                PixFaultCode.PIX_KEY_NOT_FOUND.getDefaultMessage(),
                PixFaultCode.PIX_KEY_NOT_FOUND,
                Map.of("keyValue", keyValue),
                null);
    }
}
