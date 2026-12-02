package com.miqu3iasg.banking.transaction.exception;

import com.miqu3iasg.banking.shared.exception.FaultCode;

/**
 * Fault codes for the Transaction bounded context.
 *
 * <p>Code range: {@code BANKING_TXN_001} – {@code BANKING_TXN_099}
 *
 * <p>Usage:
 *
 * <pre>{@code
 * throw BusinessException.of(TransactionFaultCode.DUPLICATE_TRANSACTION,
 *     Map.of("idempotencyKey", key, "originalTxnId", original));
 * }</pre>
 */
public enum TransactionFaultCode implements FaultCode {
    /** The TRANSACTION_NOT_FOUND. */
    TRANSACTION_NOT_FOUND("BANKING_TXN_001", "Transaction not found", 404),

    /** The INVALID_TRANSACTION_AMOUNT. */
    INVALID_TRANSACTION_AMOUNT(
            "BANKING_TXN_010", "Transaction amount must be greater than zero", 400),
    /** The INVALID_CURRENCY. */
    INVALID_CURRENCY("BANKING_TXN_011", "Currency code is invalid or unsupported", 400),

    /** The TRANSACTION_LIMIT_EXCEEDED. */
    TRANSACTION_LIMIT_EXCEEDED("BANKING_TXN_020", "Transaction exceeds allowed limit", 422),
    /** The DAILY_LIMIT_EXCEEDED. */
    DAILY_LIMIT_EXCEEDED("BANKING_TXN_021", "Daily transaction limit has been reached", 422),
    /** The DUPLICATE_TRANSACTION. */
    DUPLICATE_TRANSACTION("BANKING_TXN_022", "Duplicate transaction detected", 409),

    /** The SAME_ACCOUNT_TRANSFER. */
    SAME_ACCOUNT_TRANSFER("BANKING_TXN_030", "Source and destination accounts must differ", 400),
    /** The CURRENCY_MISMATCH. */
    CURRENCY_MISMATCH("BANKING_TXN_031", "Account currencies do not match", 422),

    /** The TRANSACTION_ALREADY_REVERSED. */
    TRANSACTION_ALREADY_REVERSED("BANKING_TXN_040", "Transaction has already been reversed", 409),
    /** The TRANSACTION_NOT_REVERSIBLE. */
    TRANSACTION_NOT_REVERSIBLE(
            "BANKING_TXN_041", "Transaction type does not support reversal", 422),
    /** The TRANSACTION_EXPIRED. */
    TRANSACTION_EXPIRED("BANKING_TXN_042", "Transaction window has expired", 422);

    /** The Code. */
    private final String code;

    /** The Default Message. */
    private final String defaultMessage;

    /** The Status. */
    private final int httpStatus;

    TransactionFaultCode(String codeValue, String defaultMessageValue, int httpStatusValue) {
        this.code = codeValue;
        this.defaultMessage = defaultMessageValue;
        this.httpStatus = httpStatusValue;
    }

    @Override
    public String getCode() {
        return code;
    }

    @Override
    public String getDefaultMessage() {
        return defaultMessage;
    }

    @Override
    public int getHttpStatus() {
        return httpStatus;
    }

    @Override
    public String toString() {
        return String.format("%s(%s)", name(), code);
    }
}
