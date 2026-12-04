package com.miqu3iasg.banking.shared.config;

/**
 * Read-only view of the Efí Bank connection settings shared by PIX and Boleto.
 *
 * <p>Implemented by {@code EfiPixProperties} and {@code EfiBoletoProperties}, each bound to its own
 * {@code efi.*} prefix. {@link EfiWebClientConfig} consumes the interface so both integrations are
 * built the same way.
 *
 * <p>{@link #certificatePath()} accepts a {@code classpath:} or {@code file:} prefix; a plain path
 * is resolved against the working directory. {@link #certificatePassword()} may be empty for
 * sandbox certificates, in which case the PKCS#12 store is opened without a password.
 */
public interface EfiProperties {

    /**
     * Base URL of the Efí Bank API, already resolved from the sandbox flag and any test override.
     *
     * @return the base URL
     */
    String baseUrl();

    /**
     * Response timeout applied to the underlying HTTP client.
     *
     * @return the timeout in seconds
     */
    int responseTimeoutInSeconds();

    /**
     * Password protecting the client PKCS#12 certificate.
     *
     * @return the certificate password, possibly empty for sandbox certificates
     */
    String certificatePassword();

    /**
     * Location of the client PKCS#12 certificate used for mTLS.
     *
     * @return the certificate path, optionally prefixed with {@code classpath:} or {@code file:}
     */
    String certificatePath();
}
