package com.miqu3iasg.banking.transaction.exception;

import com.miqu3iasg.banking.shared.exception.FaultCode;

/**
 * Fault codes for the Transaction bounded context, in the {@code BANKING_TXN_001} – {@code
 * BANKING_TXN_099} range.
 *
 * <p>The status carried by each constant is the HTTP status that {@code GlobalExceptionHandler}
 * returns for a {@code BusinessException}, so it is part of the API contract.
 *
 * <p>Built through {@code BusinessException.of}, for example:
 *
 * <pre>{@code
 * throw BusinessException.of(TransactionFaultCode.SAME_ACCOUNT_TRANSFER,
 *     Map.of("accountId", accountId));
 * }</pre>
 */
public enum TransactionFaultCode implements FaultCode {
    /** Raised by {@code InvalidCurrencyException} when {@code Money.of} does not know the code. */
    INVALID_CURRENCY("BANKING_TXN_011", "Currency code is invalid or unsupported", 400),

    /** Raised by {@code SameAccountTransferException} for a self-transfer. */
    SAME_ACCOUNT_TRANSFER("BANKING_TXN_030", "Source and destination accounts must differ", 400),
    /**
     * Raised by {@code CurrencyMismatchException} when account arithmetic mixes currencies, for
     * example a transfer whose request currency differs from the account's.
     */
    CURRENCY_MISMATCH("BANKING_TXN_031", "Account currencies do not match", 422);

    /** Public error code, for example {@code BANKING_TXN_030}. */
    private final String code;

    /** Default human-readable message, used when a caller does not supply one. */
    private final String defaultMessage;

    /** HTTP status the exception handler returns for this code. */
    private final int httpStatus;

    /**
     * Creates a constant.
     *
     * @param codeValue the public error code
     * @param defaultMessageValue the default message
     * @param httpStatusValue the HTTP status the handler returns
     */
    TransactionFaultCode(String codeValue, String defaultMessageValue, int httpStatusValue) {
        this.code = codeValue;
        this.defaultMessage = defaultMessageValue;
        this.httpStatus = httpStatusValue;
    }

    /**
     * Returns the public error code.
     *
     * @return the code, for example {@code BANKING_TXN_030}
     */
    @Override
    public String getCode() {
        return code;
    }

    /**
     * Returns the default message.
     *
     * @return the message stored on the constant
     */
    @Override
    public String getDefaultMessage() {
        return defaultMessage;
    }

    /**
     * Returns the HTTP status.
     *
     * @return the status stored on the constant, never derived from the code
     */
    @Override
    public int getHttpStatus() {
        return httpStatus;
    }

    /**
     * Formats the constant as {@code NAME(code)} for logs.
     *
     * @return the formatted constant
     */
    @Override
    public String toString() {
        return String.format("%s(%s)", name(), code);
    }
}
