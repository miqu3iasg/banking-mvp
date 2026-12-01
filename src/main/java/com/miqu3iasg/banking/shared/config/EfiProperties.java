package com.miqu3iasg.banking.shared.config;

/** Configuration properties for Efí Bank integration. */
public interface EfiProperties {

    /**
     * Base URL for the Efí Bank API.
     *
     * @return the base URL
     */
    String baseUrl();

    /**
     * Response timeout in seconds.
     *
     * @return the timeout in seconds
     */
    int responseTimeoutInSeconds();

    /**
     * Certificate password for mTLS.
     *
     * @return the certificate password
     */
    String certificatePassword();

    /**
     * Certificate path for mTLS.
     *
     * @return the certificate path
     */
    String certificatePath();
}
