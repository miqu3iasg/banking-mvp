package com.miqu3iasg.banking.account.exception;

import com.miqu3iasg.banking.shared.exception.FaultCode;

/**
 * Fault codes reserved for a customer bounded context.
 *
 * <p>Code range: {@code BANKING_CST_001} – {@code BANKING_CST_099}. There is no customer module in
 * this codebase yet: the enum lives in the account package and is used only by {@code
 * CreateAccountRequest}, which raises {@link #CUSTOMER_INVALID_INPUT}, {@link
 * #CUSTOMER_INVALID_DOCUMENT} and {@link #CUSTOMER_INVALID_EMAIL} while validating its own fields.
 * The remaining constants have no producer.
 *
 * <p>The example below uses a code that no code path throws; it documents the intended shape only.
 *
 * <pre>{@code
 * throw BusinessException.of(CustomerFaultCode.UNDERAGE_CUSTOMER,
 *     Map.of("customerId", id, "age", age, "minimumAge", 18));
 * }</pre>
 */
public enum CustomerFaultCode implements FaultCode {
    /** Reserved: no customer lookup exists. */
    CUSTOMER_NOT_FOUND("BANKING_CST_001", "Customer not found", 404),

    /** A required request field is null or blank; raised by the account request constructor. */
    CUSTOMER_INVALID_INPUT("BANKING_CST_002", "Customer input data is invalid", 422),

    /** Reserved: duplicate detection uses {@code ACCOUNT_ALREADY_EXISTS} instead. */
    CUSTOMER_ALREADY_EXISTS(
            "BANKING_CST_010", "Customer already registered with this document", 409),
    /** Reserved: no blacklist feature. */
    CUSTOMER_BLACKLISTED(
            "BANKING_CST_021", "Customer is blacklisted and cannot open accounts", 403),
    /** Reserved: no KYC workflow. */
    CUSTOMER_PENDING_KYC("BANKING_CST_022", "Customer identity verification (KYC) is pending", 403),
    /** Reserved: no KYC workflow. */
    CUSTOMER_KYC_REJECTED(
            "BANKING_CST_023", "Customer identity verification (KYC) was rejected", 403),

    /** Reserved: the customer model has no inactive state. */
    CUSTOMER_INACTIVE("BANKING_CST_030", "Customer account is inactive", 422),
    /** Reserved: no suspension feature. */
    CUSTOMER_SUSPENDED("BANKING_CST_031", "Customer has been suspended", 403),

    /**
     * The document number is null or blank; raised by the account request constructor. Check-digit
     * failures use the compliance module's own codes instead.
     */
    CUSTOMER_INVALID_DOCUMENT("BANKING_CST_040", "Customer document number is invalid", 422),
    /** Reserved: no age check is implemented. */
    UNDERAGE_CUSTOMER(
            "BANKING_CST_041",
            "Customer does not meet the minimum age requirement to open an account",
            422),
    /**
     * The e-mail is blank or does not match the request's regex; raised by the account request
     * constructor.
     */
    CUSTOMER_INVALID_EMAIL("BANKING_CST_042", "Customer email address is invalid", 422);

    /** Wire identifier, for example {@code BANKING_CST_002}. */
    private final String code;

    /** Message used when no more specific message is supplied. */
    private final String defaultMessage;

    /** HTTP status mapped by {@code GlobalExceptionHandler}. */
    private final int httpStatus;

    /**
     * Constructs a fault code.
     *
     * @param codeValue the wire identifier
     * @param defaultMessageValue the default human-readable message
     * @param httpStatusValue the HTTP status returned for this code
     */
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

    /**
     * Renders {@code NAME(code)}, the form used in logs.
     *
     * @return the enum name and wire code
     */
    @Override
    public String toString() {
        return String.format("%s(%s)", name(), code);
    }
}
