package com.miqu3iasg.banking.shared.exception;

import com.miqu3iasg.banking.transaction.exception.TransactionFaultCode;
import java.util.Map;

/**
 * Thrown when an unsupported or unrecognized currency code is used.
 *
 * <p>Carries the {@link TransactionFaultCode#INVALID_CURRENCY} fault code and the offending
 * currency code in the exception context.
 */
public class InvalidCurrencyException extends BusinessException {

    /** The Currency Code. */
    private final String currencyCode;

    /**
     * Constructs an exception for the given currency code.
     *
     * @param currencyCode the unrecognized currency code
     */
    public InvalidCurrencyException(String currencyCode) {
        super(
                TransactionFaultCode.INVALID_CURRENCY.getDefaultMessage(),
                TransactionFaultCode.INVALID_CURRENCY,
                Map.of("currencyCode", currencyCode),
                null);
        this.currencyCode = currencyCode;
    }

    /**
     * Constructs an exception for the given currency code with a cause.
     *
     * @param currencyCode the unrecognized currency code
     * @param cause the underlying cause, or {@code null}
     */
    public InvalidCurrencyException(String currencyCode, Throwable cause) {
        super(
                TransactionFaultCode.INVALID_CURRENCY.getDefaultMessage(),
                TransactionFaultCode.INVALID_CURRENCY,
                Map.of("currencyCode", currencyCode),
                cause);
        this.currencyCode = currencyCode;
    }
}
