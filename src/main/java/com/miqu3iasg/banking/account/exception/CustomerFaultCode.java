package com.miqu3iasg.banking.account.exception;

import com.miqu3iasg.banking.shared.exception.FaultCode;

/**
 * Fault codes for the Customer bounded context.
 *
 * <p>Code range: {@code BANKING_CST_001} – {@code BANKING_CST_099}
 *
 * <p>Usage:
 *
 * <pre>{@code
 * throw BusinessException.of(CustomerFaultCode.UNDERAGE_CUSTOMER,
 *     Map.of("customerId", id, "age", age, "minimumAge", 18));
 * }</pre>
 */
public enum CustomerFaultCode implements FaultCode {
    /** The CUSTOMER_NOT_FOUND. */
    CUSTOMER_NOT_FOUND("BANKING_CST_001", "Customer not found", 404),

    /** The CUSTOMER_INVALID_INPUT. */
    CUSTOMER_INVALID_INPUT("BANKING_CST_002", "Customer input data is invalid", 422),

    /** The CUSTOMER_ALREADY_EXISTS. */
    CUSTOMER_ALREADY_EXISTS(
            "BANKING_CST_010", "Customer already registered with this document", 409),
    /** The CUSTOMER_BLACKLISTED. */
    CUSTOMER_BLACKLISTED(
            "BANKING_CST_021", "Customer is blacklisted and cannot open accounts", 403),
    /** The CUSTOMER_PENDING_KYC. */
    CUSTOMER_PENDING_KYC("BANKING_CST_022", "Customer identity verification (KYC) is pending", 403),
    /** The CUSTOMER_KYC_REJECTED. */
    CUSTOMER_KYC_REJECTED(
            "BANKING_CST_023", "Customer identity verification (KYC) was rejected", 403),

    /** The CUSTOMER_INACTIVE. */
    CUSTOMER_INACTIVE("BANKING_CST_030", "Customer account is inactive", 422),
    /** The CUSTOMER_SUSPENDED. */
    CUSTOMER_SUSPENDED("BANKING_CST_031", "Customer has been suspended", 403),

    /** The CUSTOMER_INVALID_DOCUMENT. */
    CUSTOMER_INVALID_DOCUMENT("BANKING_CST_040", "Customer document number is invalid", 422),
    /** The UNDERAGE_CUSTOMER. */
    UNDERAGE_CUSTOMER(
            "BANKING_CST_041",
            "Customer does not meet the minimum age requirement to open an account",
            422),
    /** The CUSTOMER_INVALID_EMAIL. */
    CUSTOMER_INVALID_EMAIL("BANKING_CST_042", "Customer email address is invalid", 422);

    /** The Code. */
    private final String code;

    /** The Default Message. */
    private final String defaultMessage;

    /** The Status. */
    private final int httpStatus;

    CustomerFaultCode(String codeValue, String defaultMessageValue, int httpStatusValue) {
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
