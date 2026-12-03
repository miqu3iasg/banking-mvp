package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when a PIX key with the same value already exists for an account.
 *
 * <p>Carries the {@link PixFaultCode#PIX_KEY_ALREADY_EXISTS} fault code.
 */
public class PixKeyAlreadyExistsException extends BusinessException {

    /**
     * Constructs an exception for the given key value.
     *
     * @param keyValue the PIX key value that already exists
     */
    public PixKeyAlreadyExistsException(String keyValue) {
        super(
                "Pix key with value '%s' already exists.".formatted(keyValue),
                PixFaultCode.PIX_KEY_ALREADY_EXISTS,
                Map.of("keyValue", keyValue),
                null);
    }
}
