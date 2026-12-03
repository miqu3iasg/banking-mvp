package com.miqu3iasg.banking.shared.exception;

/**
 * Thrown when an idempotency cache entry cannot be deserialized to its target type.
 *
 * <p>The payload is truncated to 200 characters in the message to avoid exposing excessively large
 * content in logs. Extends {@link IllegalStateException}, not {@link BusinessException}, so it is
 * mapped to {@code 500 INTERNAL_ERROR}.
 */
public class IdempotencyCacheCorruptException extends IllegalStateException {

    /**
     * Constructs an exception for a corrupt cache entry.
     *
     * @param targetType the class the entry could not be deserialized to
     * @param payload the raw payload string (truncated in the message)
     * @param cause the underlying deserialization cause, or {@code null}
     */
    public IdempotencyCacheCorruptException(Class<?> targetType, String payload, Throwable cause) {
        super(
                "Corrupt idempotency cache entry: cannot deserialize to [%s]. Payload (truncated): [%.200s]"
                        .formatted(targetType.getName(), payload),
                cause);
    }
}
