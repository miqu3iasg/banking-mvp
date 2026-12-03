package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.shared.exception.FaultCode;

/**
 * Fault codes for the PIX bounded context.
 *
 * <p>Code range: {@code BANKING_PIX_001} – {@code BANKING_PIX_099}
 */
public enum PixFaultCode implements FaultCode {
    /** The PIX_CHARGE_NOT_FOUND. */
    PIX_CHARGE_NOT_FOUND("BANKING_PIX_001", "PIX charge not found", 404),
    /** The PIX_KEY_NOT_FOUND. */
    PIX_KEY_NOT_FOUND("BANKING_PIX_002", "PIX key not found", 404),

    /** The PIX_KEY_ALREADY_EXISTS. */
    PIX_KEY_ALREADY_EXISTS("BANKING_PIX_010", "PIX key already exists", 409),
    /** The PIX_CHARGE_ALREADY_EXISTS. */
    PIX_CHARGE_ALREADY_EXISTS(
            "BANKING_PIX_011", "PIX charge already exists for this account and amount", 409),

    /** The INVALID_PIX_STATE_TRANSITION. */
    INVALID_PIX_STATE_TRANSITION("BANKING_PIX_020", "Invalid state transition for PIX charge", 422),
    /** The PIX_CHARGE_EXPIRED. */
    PIX_CHARGE_EXPIRED("BANKING_PIX_021", "PIX charge has expired", 422),

    /** The PIX_GATEWAY_UNAVAILABLE. */
    PIX_GATEWAY_UNAVAILABLE("BANKING_PIX_030", "PIX gateway is currently unavailable", 503);

    /** The Code. */
    private final String code;

    /** The Default Message. */
    private final String defaultMessage;

    /** The Status. */
    private final int httpStatus;

    PixFaultCode(String codeValue, String defaultMessageValue, int httpStatusValue) {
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
