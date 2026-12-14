package com.miqu3iasg.banking.pix.exception;

import com.miqu3iasg.banking.shared.exception.FaultCode;

/**
 * Fault codes for the PIX bounded context.
 *
 * <p>Code range: {@code BANKING_PIX_001} – {@code BANKING_PIX_099}. The HTTP status carried by each
 * constant is the one the global exception handler returns to the client.
 *
 * <p>{@link #PIX_CHARGE_ALREADY_EXISTS} and {@link #PIX_CHARGE_EXPIRED} have no producer in
 * production code; they are declared but never thrown.
 */
public enum PixFaultCode implements FaultCode {
    /**
     * A charge lookup found no charge. Also used when the charge exists but belongs to another
     * user, so absence and denial are indistinguishable.
     */
    PIX_CHARGE_NOT_FOUND("BANKING_PIX_001", "PIX charge not found", 404),
    /**
     * A key lookup found no key. Also used when the key is not owned by the account or is no longer
     * active.
     */
    PIX_KEY_NOT_FOUND("BANKING_PIX_002", "PIX key not found", 404),

    /** An active key with the same value already exists; uniqueness is global, not per account. */
    PIX_KEY_ALREADY_EXISTS("BANKING_PIX_010", "PIX key already exists", 409),
    /** Declared for duplicate-charge detection; no production code throws it. */
    PIX_CHARGE_ALREADY_EXISTS(
            "BANKING_PIX_011", "PIX charge already exists for this account and amount", 409),

    /** A charge transition violates the status matrix; raised by {@code PixCharge}. */
    INVALID_PIX_STATE_TRANSITION("BANKING_PIX_020", "Invalid state transition for PIX charge", 422),
    /** Declared for expired-charge rejection; no production code throws it. */
    PIX_CHARGE_EXPIRED("BANKING_PIX_021", "PIX charge has expired", 422),

    /**
     * The Efí PIX gateway could not be reached or returned an error. Also the code carried by HTTP
     * 401 responses, through {@code PixAuthenticationException}.
     */
    PIX_GATEWAY_UNAVAILABLE("BANKING_PIX_030", "PIX gateway is currently unavailable", 503);

    /** Stable code in the {@code BANKING_PIX_<NNN>} format, returned to clients. */
    private final String code;

    /** Client-facing message used when the exception does not supply a more specific detail. */
    private final String defaultMessage;

    /** HTTP status the global exception handler returns for this code. */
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
