package com.miqu3iasg.banking.account.exception;

import com.miqu3iasg.banking.shared.exception.BusinessException;
import java.util.Map;

/**
 * Thrown when an attempt is made to open an account with a document number that is already
 * registered.
 *
 * <p>Carries the {@link AccountFaultCode#ACCOUNT_ALREADY_EXISTS} fault code (HTTP 409) and the
 * document number in the context.
 *
 * <p>{@code AccountService} also throws this for <em>any</em> {@code
 * DataIntegrityViolationException} raised while inserting the account, not only a duplicate key. A
 * document longer than the 18-char column therefore reports "already exists" too.
 *
 * <p>The message and the context contain the unmasked CPF/CNPJ, so the value reaches the client and
 * the logs.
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
