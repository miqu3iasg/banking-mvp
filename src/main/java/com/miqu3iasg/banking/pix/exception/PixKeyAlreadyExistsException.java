package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when an active PIX key with the same value already exists.
 *
 * <p>Uniqueness is global, not per account: the check and the database partial unique index both
 * ignore the owning account. Carries {@link PixFaultCode#PIX_KEY_ALREADY_EXISTS} (HTTP 409) and the
 * key value as fault detail.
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
