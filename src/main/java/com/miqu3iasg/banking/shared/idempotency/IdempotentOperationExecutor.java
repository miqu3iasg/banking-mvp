package com.miqu3iasg.banking.shared.idempotency;

import com.miqu3iasg.banking.shared.exception.IdempotencyTimeoutException;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Orchestrates idempotent execution of mutating operations.
 *
 * <p>Acts as a gatekeeper: if the idempotency key was already processed, it returns the stored
 * response without touching the business layer. Only new keys result in the action being executed.
 * Losing threads in concurrent contention await the winner's result.
 *
 * <p>Every mutating endpoint requires an {@code X-Idempotency-Key} header, and this executor is the
 * entry point for all idempotent operations (deposits, withdrawals, transfers, PIX charges, boleto
 * issuance).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotentOperationExecutor {

    /** The Idempotency Service. */
    private final IdempotencyService idempotencyService;

    /**
     * Executes the given action idempotently for the supplied key and operation type.
     *
     * <p>If the response type is {@code Void}, the action is executed without returning a result.
     * Otherwise, a cached response is returned on a hit, the key is claimed, the action runs, and
     * the result is stored.
     *
     * @param idempotencyKey the idempotency key, never {@code null}
     * @param operation the operation type, never {@code null}
     * @param responseType the expected response type, never {@code null}
     * @param action the business action to execute, never {@code null}
     * @param <T> the response type
     * @return the action result, or the cached result if the key was already processed
     * @throws IdempotencyTimeoutException if the winner does not complete in time
     */
    public <T> T execute(
            String idempotencyKey, String operation, Class<T> responseType, Supplier<T> action) {
        if (isVoid(responseType)) {
            executeVoid(idempotencyKey, operation, action);

            return null;
        }

        var cached = idempotencyService.findCachedResponse(idempotencyKey, responseType);
        if (cached.isPresent()) {
            log.debug("idempotency HIT: operation=[{}] key=[{}]", operation, idempotencyKey);
            return cached.get();
        }

        boolean winner = idempotencyService.claimKey(idempotencyKey, operation);
        if (!winner) {
            log.debug(
                    "idempotency LOSER: operation=[{}] key=[{}]; awaiting winner",
                    operation,
                    idempotencyKey);
            return idempotencyService
                    .awaitCompletedResponse(idempotencyKey, responseType)
                    .orElseThrow(() -> new IdempotencyTimeoutException(idempotencyKey));
        }

        try {
            T response = action.get();
            idempotencyService.completeKey(idempotencyKey, operation, response);
            return response;
        } catch (Exception e) {
            idempotencyService.deletePendingKey(idempotencyKey);
            throw e;
        }
    }

    /**
     * Executes a void (no-return) action idempotently. Duplicates from losing threads are
     * suppressed.
     *
     * @param idempotencyKey the idempotency key, never {@code null}
     * @param operation the operation type, never {@code null}
     * @param action the business action to execute, never {@code null}
     * @param <T> unused type parameter
     */
    private <T> void executeVoid(String idempotencyKey, String operation, Supplier<T> action) {
        boolean winner = idempotencyService.claimKey(idempotencyKey, operation);
        if (!winner) {
            log.debug(
                    "Idempotency LOSER (void): operation=[{}] key=[{}]; duplicate suppressed",
                    operation,
                    idempotencyKey);
            return;
        }

        try {
            action.get();
            idempotencyService.completeKey(idempotencyKey, operation, null);
        } catch (Exception e) {
            idempotencyService.deletePendingKey(idempotencyKey);
            throw e;
        }
    }

    private boolean isVoid(Class<?> type) {
        return type == Void.class || type == void.class;
    }
}
