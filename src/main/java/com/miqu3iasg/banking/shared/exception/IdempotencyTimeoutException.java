package com.miqu3iasg.banking.shared.exception;

/**
 * Thrown when an idempotency operation times out waiting for a concurrent winner to complete.
 *
 * <p>Raised by {@code IdempotentOperationExecutor} when the winner does not complete before its
 * polling budget is exhausted. Not a {@link BusinessException}, so it surfaces as {@code 500
 * INTERNAL_ERROR}.
 */
public class IdempotencyTimeoutException extends RuntimeException {

    /** Key whose winner did not complete in time; exposed through {@link #getIdempotencyKey()}. */
    private final String idempotencyKey;

    /**
     * Constructs an exception for the given idempotency key.
     *
     * @param idempotencyKeyValue the key that timed out
     */
    public IdempotencyTimeoutException(String idempotencyKeyValue) {
        super("Timed out waiting for idempotency winner: key=[%s]".formatted(idempotencyKeyValue));
        this.idempotencyKey = idempotencyKeyValue;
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
