package com.miqu3iasg.banking.shared.exception;

/**
 * Marker interface for domain-specific fault codes.
 *
 * <p>Implementations expose a machine-readable error identifier, a default human-readable message,
 * and an HTTP status code. Codes follow the pattern {@code BANKING_<DOM>_<SEQ>} (e.g. {@code
 * BANKING_ACCOUNT_001}).
 */
public interface FaultCode {

    /**
     * Machine-readable error identifier. Format: {@code BANKING_<DOMAIN_PREFIX>_<SEQUENCE>}
     * Example: {@code BANKING_ACC_001}
     *
     * @return the error code
     */
    String getCode();

    /**
     * Default human-readable error message.
     *
     * @return the default message
     */
    String getDefaultMessage();

    /**
     * HTTP status code to return to the client.
     *
     * @return the HTTP status code
     */
    int getHttpStatus();
}
