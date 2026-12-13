package com.miqu3iasg.banking.transaction.exception;

import com.miqu3iasg.banking.shared.exception.FaultCode;

/**
 * Fault codes for the Transaction bounded context, in the {@code BANKING_TXN_001} – {@code
 * BANKING_TXN_099} range.
 *
 * <p>The status carried by each constant is the HTTP status that {@code GlobalExceptionHandler}
 * returns for a {@code BusinessException}, so it is part of the API contract.
 *
 * <p>Eight of the eleven constants have no producer today: there is no transaction lookup,
 * reversal, limit or expiry flow, and duplicate protection is handled by the idempotency layer
 * instead of {@link #DUPLICATE_TRANSACTION}. Only {@link #INVALID_CURRENCY}, {@link
 * #SAME_ACCOUNT_TRANSFER} and {@link #CURRENCY_MISMATCH} can be raised by the current code.
 *
 * <p>Built through {@code BusinessException.of}, for example:
 *
 * <pre>{@code
 * throw BusinessException.of(TransactionFaultCode.DUPLICATE_TRANSACTION,
 *     Map.of("idempotencyKey", key, "originalTxnId", original));
 * }</pre>
 */
public enum TransactionFaultCode implements FaultCode {
    /** Declared for a transaction lookup that does not exist; nothing throws it. */
    TRANSACTION_NOT_FOUND("BANKING_TXN_001", "Transaction not found", 404),

    /**
     * Never thrown: a non-positive amount is rejected earlier by {@code Money} and by the
     * {@code @Positive} constraint on the request DTO, which produce a 400 through another path.
     */
    INVALID_TRANSACTION_AMOUNT(
            "BANKING_TXN_010", "Transaction amount must be greater than zero", 400),
    /** Raised by {@code InvalidCurrencyException} when {@code Money.of} does not know the code. */
    INVALID_CURRENCY("BANKING_TXN_011", "Currency code is invalid or unsupported", 400),

    /** Never thrown: no per-transaction limit is enforced. */
    TRANSACTION_LIMIT_EXCEEDED("BANKING_TXN_020", "Transaction exceeds allowed limit", 422),
    /** Never thrown: no daily limit is enforced. */
    DAILY_LIMIT_EXCEEDED("BANKING_TXN_021", "Daily transaction limit has been reached", 422),
    /** Never thrown: replays are answered by the idempotency layer, not by this code. */
    DUPLICATE_TRANSACTION("BANKING_TXN_022", "Duplicate transaction detected", 409),

    /** Raised by {@code SameAccountTransferException} for a self-transfer. */
    SAME_ACCOUNT_TRANSFER("BANKING_TXN_030", "Source and destination accounts must differ", 400),
    /**
     * Raised by {@code CurrencyMismatchException} when account arithmetic mixes currencies, for
     * example a transfer whose request currency differs from the account's.
     */
    CURRENCY_MISMATCH("BANKING_TXN_031", "Account currencies do not match", 422),

    /** Never thrown: no reversal flow exists. */
    TRANSACTION_ALREADY_REVERSED("BANKING_TXN_040", "Transaction has already been reversed", 409),
    /** Never thrown: no reversal flow exists. */
    TRANSACTION_NOT_REVERSIBLE(
            "BANKING_TXN_041", "Transaction type does not support reversal", 422),
    /** Never thrown: no transaction expiry is tracked. */
    TRANSACTION_EXPIRED("BANKING_TXN_042", "Transaction window has expired", 422);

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
