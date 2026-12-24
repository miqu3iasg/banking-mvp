package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when a PIX key cannot be returned, deleted or used.
 *
 * <p>Carries {@link PixFaultCode#PIX_KEY_NOT_FOUND} (HTTP 404). {@code PixKeyService} throws it
 * when the key does not exist, belongs to another account, or is not active; {@code PixService}
 * throws it when an account has no active key to create a charge.
 */
public class PixKeyNotFoundException extends BusinessException {

    /**
     * Constructs an exception for the given key value.
     *
     * <p>Callers pass either the key value or its textual identifier, depending on the operation;
     * the value is only used as fault detail.
     *
     * @param keyValue the key value or identifier that was not found
     */
    public PixKeyNotFoundException(String keyValue) {
        super(
                PixFaultCode.PIX_KEY_NOT_FOUND.getDefaultMessage(),
                PixFaultCode.PIX_KEY_NOT_FOUND,
                Map.of("keyValue", keyValue),
                null);
    }
}
