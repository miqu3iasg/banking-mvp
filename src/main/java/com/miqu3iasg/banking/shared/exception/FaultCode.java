package com.miqu3iasg.banking.shared.exception;

/**
 * Marker interface for domain-specific fault codes.
 *
 * <p>Implementations expose a machine-readable error identifier, a default human-readable message,
 * and an HTTP status code. Codes follow the pattern {@code BANKING_<DOM>_<SEQ>}, where the domain
 * segment is three letters ({@code ACC}, {@code CST}, {@code TXN}, {@code AUTH}, {@code PIX},
 * {@code BOLETO}) and the sequence is a zero-padded number within that domain, for example {@code
 * BANKING_ACC_001}.
 *
 * <p>The code is the stable contract with clients and monitoring. The enum constant name is
 * internal and does not always match the sequence — {@code AuthFaultCode.AUTH_007}, for example,
 * carries {@code BANKING_AUTH_018} — so never derive the code from the constant name.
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
     * Default human-readable error message, used when no more specific message is supplied.
     *
     * @return the default message
     */
    String getDefaultMessage();

    /**
     * HTTP status code returned to the client when this fault is raised.
     *
     * @return the HTTP status code
     */
    int getHttpStatus();
}
