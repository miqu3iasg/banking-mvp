package com.miqu3iasg.banking.shared.exception;

import com.miqu3iasg.banking.transaction.exception.TransactionFaultCode;
import java.util.Currency;
import java.util.Map;

/**
 * Thrown when an operation involves monetary amounts in different currencies.
 *
 * <p>Carries the {@link TransactionFaultCode#CURRENCY_MISMATCH} fault code and both currency codes
 * in the exception context, under {@code leftCurrency} and {@code rightCurrency}.
 */
public final class CurrencyMismatchException extends BusinessException {

    /**
     * Constructs an exception for the given pair of currencies.
     *
     * @param left the first currency, never {@code null}
     * @param right the second currency, never {@code null}
     */
    public CurrencyMismatchException(Currency left, Currency right) {
        super(
                "Cannot operate on different currencies: %s vs %s"
                        .formatted(left.getCurrencyCode(), right.getCurrencyCode()),
                TransactionFaultCode.CURRENCY_MISMATCH,
                Map.of(
                        "leftCurrency", left.getCurrencyCode(),
                        "rightCurrency", right.getCurrencyCode()),
                null);
    }
}
