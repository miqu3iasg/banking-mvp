package com.miqu3iasg.banking.account.exception;

import com.miqu3iasg.banking.shared.exception.FaultCode;

/**
 * Fault codes for the Account bounded context.
 *
 * <p>Code range: {@code BANKING_ACC_001} – {@code BANKING_ACC_099}
 *
 * <p>Usage:
 *
 * <pre>{@code
 * throw BusinessException.of(AccountFaultCode.ACCOUNT_NOT_FOUND,
 *     Map.of("accountId", id));
 * }</pre>
 */
public enum AccountFaultCode implements FaultCode {
    /** The ACCOUNT_NOT_FOUND. */
    ACCOUNT_NOT_FOUND("BANKING_ACC_001", "Account not found", 404),
    /** The ACCOUNT_HOLDER_NOT_FOUND. */
    ACCOUNT_HOLDER_NOT_FOUND("BANKING_ACC_002", "Account holder not found", 404),

    /** The ACCOUNT_ALREADY_EXISTS. */
    ACCOUNT_ALREADY_EXISTS("BANKING_ACC_010", "Account already exists for this customer", 409),

    /** The ACCOUNT_INACTIVE. */
    ACCOUNT_INACTIVE("BANKING_ACC_020", "Account is inactive", 422),
    /** The ACCOUNT_BLOCKED. */
    ACCOUNT_BLOCKED("BANKING_ACC_021", "Account is blocked due to suspicious activity", 403),
    /** The ACCOUNT_NOT_BLOCKED. */
    ACCOUNT_NOT_BLOCKED("BANKING_ACC_022", "Account is not blocked", 422),
    /** The ACCOUNT_FROZEN. */
    ACCOUNT_FROZEN("BANKING_ACC_023", "Account is frozen by court order", 403),
    /** The ACCOUNT_CLOSED. */
    ACCOUNT_CLOSED("BANKING_ACC_024", "Account has been permanently closed", 422),

    /** The INSUFFICIENT_FUNDS. */
    INSUFFICIENT_FUNDS("BANKING_ACC_030", "Insufficient funds to complete the operation", 422),
    /** The ACCOUNT_HAS_POSITIVE_BALANCE. */
    ACCOUNT_HAS_POSITIVE_BALANCE(
            "BANKING_ACC_031", "Account has a positive balance and cannot be closed", 422),
    /** The BALANCE_BELOW_MINIMUM. */
    BALANCE_BELOW_MINIMUM("BANKING_ACC_032", "Balance would fall below required minimum", 422);

    /** The Code. */
    private final String code;

    /** The Default Message. */
    private final String defaultMessage;

    /** The Status. */
    private final int httpStatus;

    AccountFaultCode(String codeValue, String defaultMessageValue, int httpStatusValue) {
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
