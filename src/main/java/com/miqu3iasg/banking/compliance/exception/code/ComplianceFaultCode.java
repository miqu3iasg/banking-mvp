package com.miqu3iasg.banking.compliance.exception.code;

import com.miqu3iasg.banking.shared.exception.FaultCode;

/**
 * Fault codes for the Compliance bounded context.
 *
 * <p>Code range: {@code BANKING_COMP_001} – {@code BANKING_COMP_099}
 */
public enum ComplianceFaultCode implements FaultCode {
    /** The INVALID_CNPJ. */
    INVALID_CNPJ("BANKING_COMP_001", "Invalid CNPJ: check digits do not match.", 400),
    /** The INVALID_CPF. */
    INVALID_CPF("BANKING_COMP_002", "Invalid CPF: check digits do not match.", 400),
    /** The COMPLIANCE_SERVICE_UNAVAILABLE. */
    COMPLIANCE_SERVICE_UNAVAILABLE(
            "BANKING_COMP_003", "Compliance service is currently unavailable.", 503),
    /** The CNPJ_NOT_FOUND. */
    CNPJ_NOT_FOUND("BANKING_COMP_004", "CNPJ not found in compliance service", 404),
    /** The CPF_ALL_SAME_DIGITS. */
    CPF_ALL_SAME_DIGITS("BANKING_COMP_005", "CPF cannot have all digits the same", 400),
    /** The UNKNOWN_ERROR. */
    UNKNOWN_ERROR("BANKING_COMP_999", "An unknown error occurred in the compliance service", 500);

    /** The Code. */
    private final String code;

    /** The Default Message. */
    private final String defaultMessage;

    /** The Status. */
    private final int httpStatus;

    ComplianceFaultCode(String codeValue, String defaultMessageValue, int httpStatusValue) {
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
