package com.miqu3iasg.banking.boleto.exception;

import com.miqu3iasg.banking.shared.exception.FaultCode;
import org.springframework.http.HttpStatus;

/**
 * Fault codes for the Boleto bounded context.
 *
 * <p>Code range: {@code BANKING_BOLETO_001} – {@code BANKING_BOLETO_099}
 */
public enum BoletoFaultCode implements FaultCode {

    // Standardized fault codes following same pattern as PIX
    /** The BOLETO_NOT_FOUND. */
    BOLETO_NOT_FOUND("BANKING_BOLETO_001", "Boleto not found", HttpStatus.NOT_FOUND.value()),
    /** The BOLETO_GATEWAY_ERROR. */
    BOLETO_GATEWAY_ERROR(
            "BANKING_BOLETO_002",
            "Error communicating with boleto provider",
            HttpStatus.BAD_GATEWAY.value()),
    /** The INVALID_BOLETO_STATE_TRANSITION. */
    INVALID_BOLETO_STATE_TRANSITION(
            "BANKING_BOLETO_003", "Invalid boleto status transition", HttpStatus.CONFLICT.value()),
    /** The BOLETO_ALREADY_PAID. */
    BOLETO_ALREADY_PAID(
            "BANKING_BOLETO_004", "Boleto has already been paid", HttpStatus.CONFLICT.value()),
    /** The BOLETO_ALREADY_EXPIRED. */
    BOLETO_ALREADY_EXPIRED(
            "BANKING_BOLETO_005", "Boleto has already expired", HttpStatus.CONFLICT.value());

    /** The Code. */
    private final String code;

    /** The Default Message. */
    private final String defaultMessage;

    /** The Status. */
    private final int httpStatus;

    BoletoFaultCode(String codeValue, String defaultMessageValue, int httpStatusValue) {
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
