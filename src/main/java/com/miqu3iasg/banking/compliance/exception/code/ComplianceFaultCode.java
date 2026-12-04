package com.miqu3iasg.banking.compliance.exception.code;

import com.miqu3iasg.banking.shared.exception.FaultCode;

/**
 * Fault codes for the Compliance bounded context.
 *
 * <p>Code range: {@code BANKING_COMP_001} – {@code BANKING_COMP_099}. {@code BANKING_COMP_005}
 * ({@code CPF_ALL_SAME_DIGITS}) is declared but never thrown: the validator reports repeated digits
 * through {@code INVALID_CPF} instead. {@code BANKING_COMP_999} is outside the documented range and
 * reserved as a catch-all.
 */
public enum ComplianceFaultCode implements FaultCode {
    /** A CNPJ failed check-digit validation. */
    INVALID_CNPJ("BANKING_COMP_001", "Invalid CNPJ: check digits do not match.", 400),
    /** A CPF failed check-digit validation, was blank, or had an unsupported length. */
    INVALID_CPF("BANKING_COMP_002", "Invalid CPF: check digits do not match.", 400),
    /** BrasilAPI returned an error, timed out, or sent an empty body. */
    COMPLIANCE_SERVICE_UNAVAILABLE(
            "BANKING_COMP_003", "Compliance service is currently unavailable.", 503),
    /** BrasilAPI returned 404 for the requested CNPJ. */
    CNPJ_NOT_FOUND("BANKING_COMP_004", "CNPJ not found in compliance service", 404),
    /** Declared for a CPF with a single repeated digit; currently never thrown. */
    CPF_ALL_SAME_DIGITS("BANKING_COMP_005", "CPF cannot have all digits the same", 400),
    /** Catch-all for unexpected compliance failures. */
    UNKNOWN_ERROR("BANKING_COMP_999", "An unknown error occurred in the compliance service", 500);

    /** Stable external code, for example {@code BANKING_COMP_001}. */
    private final String code;

    /** Message used when an exception does not supply its own. */
    private final String defaultMessage;

    /** HTTP status the global handler maps this fault to. */
    private final int httpStatus;

    /**
     * Constructs a fault code.
     *
     * @param codeValue the external code
     * @param defaultMessageValue the default message
     * @param httpStatusValue the HTTP status
     */
    ComplianceFaultCode(String codeValue, String defaultMessageValue, int httpStatusValue) {
        this.code = codeValue;
        this.defaultMessage = defaultMessageValue;
        this.httpStatus = httpStatusValue;
    }

    /**
     * Returns the stable external code.
     *
     * @return the code, for example {@code BANKING_COMP_001}
     */
    @Override
    public String getCode() {
        return code;
    }

    /**
     * Returns the default message.
     *
     * @return the message
     */
    @Override
    public String getDefaultMessage() {
        return defaultMessage;
    }

    /**
     * Returns the HTTP status mapped to this fault.
     *
     * @return the status code
     */
    @Override
    public int getHttpStatus() {
        return httpStatus;
    }

    /**
     * Renders the constant as {@code NAME(code)} for logs.
     *
     * @return the formatted representation
     */
    @Override
    public String toString() {
        return String.format("%s(%s)", name(), code);
    }
}
