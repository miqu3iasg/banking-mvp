package com.miqu3iasg.banking.shared.exception;

/** Thrown when an idempotency purge operation is interrupted during a batch delay. */
public class PurgeInterruptedException extends RuntimeException {

    /**
     * Constructs an exception wrapping the interruption cause.
     *
     * @param cause the underlying {@link InterruptedException}, or {@code null}
     */
    public PurgeInterruptedException(InterruptedException cause) {
        super("Idempotency purge interrupted during batch delay", cause);
    }
}
