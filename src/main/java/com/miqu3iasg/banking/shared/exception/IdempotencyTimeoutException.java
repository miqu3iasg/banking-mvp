package com.miqu3iasg.banking.shared.exception;

/** Thrown when an idempotency operation times out waiting for a concurrent winner to complete. */
public class IdempotencyTimeoutException extends RuntimeException {

    /** The Idempotency Key. */
    private final String idempotencyKey;

    /**
     * Constructs an exception for the given idempotency key.
     *
     * @param idempotencyKey the idempotency key that timed out
     */
    public IdempotencyTimeoutException(String idempotencyKey) {
        super("Timed out waiting for idempotency winner: key=[%s]".formatted(idempotencyKey));
        this.idempotencyKey = idempotencyKey;
    }

    /**
     * Returns the idempotency key that timed out.
     *
     * @return the idempotency key
     */
    public String getIdempotencyKey() {
        return idempotencyKey;
    }
}
