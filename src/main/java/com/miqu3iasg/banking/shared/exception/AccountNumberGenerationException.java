package com.miqu3iasg.banking.shared.exception;

/**
 * Thrown when the system cannot generate a unique account number after the configured number of
 * attempts.
 *
 * <p>Indicates that the database sequence is likely corrupted or out of sync and requires immediate
 * investigation.
 */
public class AccountNumberGenerationException extends RuntimeException {

    /** The Message Template. */
    private static final String MESSAGE_TEMPLATE =
            "Unable to generate a unique account number after %d attempts. "
                    + "The database sequence is likely corrupted or out of sync — immediate investigation required.";

    /**
     * Constructs an exception for the given number of failed attempts.
     *
     * @param attempts the number of failed generation attempts
     */
    public AccountNumberGenerationException(int attempts) {
        super(String.format(MESSAGE_TEMPLATE, attempts));
    }
}
