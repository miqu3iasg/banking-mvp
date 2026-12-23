package com.miqu3iasg.banking.shared.exception;

/**
 * Fault codes for the shared idempotency infrastructure.
 *
 * <p>Uses the three-letter {@code IDM} domain segment because idempotency is shared by all banking
 * modules.
 */
public enum IdempotencyFaultCode implements FaultCode {

    /**
     * Raised when a request reuses a client key that belongs to a pre-migration global row whose
     * original owner cannot be established.
     */
    LEGACY_KEY_CONFLICT(
            "BANKING_IDM_001",
            "Idempotency key conflicts with a pre-migration key; retry with a new key",
            409);

    /** Public error code, for example {@code BANKING_IDM_001}. */
    private final String code;

    /** Default human-readable message, used when no more specific message is supplied. */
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
    IdempotencyFaultCode(String codeValue, String defaultMessageValue, int httpStatusValue) {
        this.code = codeValue;
        this.defaultMessage = defaultMessageValue;
        this.httpStatus = httpStatusValue;
    }

    /**
     * Returns the public error code.
     *
     * @return the code, for example {@code BANKING_IDM_001}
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
