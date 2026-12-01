package com.miqu3iasg.banking.account.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when an attempt is made to open an account with a document number that is already
 * registered.
 *
 * <p>Carries the {@link AccountFaultCode#ACCOUNT_ALREADY_EXISTS} fault code.
 */
public class AccountAlreadyExistsException extends BusinessException {

    /**
     * Constructs an exception for the given document number.
     *
     * @param documentNumber the document number that is already registered
     */
    public AccountAlreadyExistsException(String documentNumber) {
        super(
                String.format("An account with document number %s already exists", documentNumber),
                AccountFaultCode.ACCOUNT_ALREADY_EXISTS,
                Map.of("documentNumber", documentNumber),
                null);
    }

    /**
     * Constructs an exception for the given document number with a cause.
     *
     * @param documentNumber the document number that is already registered
     * @param cause the underlying cause, or {@code null}
     */
    public AccountAlreadyExistsException(String documentNumber, Throwable cause) {
        super(
                String.format("An account with document number %s already exists", documentNumber),
                AccountFaultCode.ACCOUNT_ALREADY_EXISTS,
                Map.of("documentNumber", documentNumber),
                cause);
    }
}
