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
 *
 * <p>Void operations take a different path: they skip the response cache, store a {@code null}
 * response, and suppress duplicates once the claim is lost.
 *
 * <p>Design: ADR-0002 ({@code docs/adr/0002-database-based-idempotency.md}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotentOperationExecutor {

    /** Owner scope shared by internal callers such as PIX and boleto webhooks. */
    public static final String SYSTEM_SCOPE = "system";

    /** Claim, complete, await and delete operations for idempotency rows. */
    private final IdempotencyService idempotencyService;

    /**
     * Executes the given action idempotently for the supplied key and operation type.
     *
     * <p>If the response type is {@code Void}, the action is executed without returning a result.
     * Otherwise, a cached response is returned on a hit, the key is claimed, the action runs, and
     * the result is stored.
     *
     * <p>The action runs only for the claim winner. A loser waits for the winner's response; if it
     * does not arrive within the wait budget, the call fails with {@link
     * IdempotencyTimeoutException} rather than executing the action a second time. If the action
     * throws, the pending key is deleted before the exception propagates, so a retry can claim it.
     *
     * @param ownerId the owning scope (user identifier or system scope), never {@code null}
     * @param idempotencyKey the idempotency key, never {@code null}
     * @param operation the operation type, never {@code null}
     * @param responseType the expected response type, never {@code null}
     * @param action the business action to execute, never {@code null}
     * @param <T> the response type
     * @return the action result, or the cached result if the key was already processed; {@code
     *     null} for a {@code Void} response type
     * @throws IdempotencyTimeoutException if the winner does not complete in time
     */
    public <T> T execute(
            String ownerId,
            String idempotencyKey,
            String operation,
            Class<T> responseType,
            Supplier<T> action) {
        if (isVoid(responseType)) {
            executeVoid(ownerId, idempotencyKey, operation, action);

            return null;
        }

        var cached = idempotencyService.findCachedResponse(ownerId, idempotencyKey, responseType);
        if (cached.isPresent()) {
            log.debug("idempotency HIT: operation=[{}] key=[{}]", operation, idempotencyKey);
            return cached.get();
        }

        boolean winner = idempotencyService.claimKey(ownerId, idempotencyKey, operation);
        if (!winner) {
            log.debug(
                    "idempotency LOSER: operation=[{}] key=[{}]; awaiting winner",
                    operation,
                    idempotencyKey);
            return idempotencyService
                    .awaitCompletedResponse(ownerId, idempotencyKey, responseType)
                    .orElseThrow(() -> new IdempotencyTimeoutException(idempotencyKey));
        }

        try {
            T response = action.get();
            idempotencyService.completeKey(ownerId, idempotencyKey, operation, response);
            return response;
        } catch (Exception e) {
            idempotencyService.deletePendingKey(ownerId, idempotencyKey);
            throw e;
        }
    }

    /**
     * Executes a void action idempotently, suppressing duplicates from losing threads.
     *
     * <p>There is no response to replay, so the cache is not consulted: a duplicate is detected by
     * losing the claim and then silently ignored. The winner stores a {@code null} response to mark
     * the key complete. As in {@link #execute}, a failure deletes the pending key so a retry can
     * run the action again.
     *
     * @param ownerId the owning scope, never {@code null}
     * @param idempotencyKey the idempotency key, never {@code null}
     * @param operation the operation type, never {@code null}
     * @param action the business action to execute, never {@code null}
     * @param <T> unused type parameter
     */
    private <T> void executeVoid(
            String ownerId, String idempotencyKey, String operation, Supplier<T> action) {
        boolean winner = idempotencyService.claimKey(ownerId, idempotencyKey, operation);
        if (!winner) {
            log.debug(
                    "Idempotency LOSER (void): operation=[{}] key=[{}]; duplicate suppressed",
                    operation,
                    idempotencyKey);
            return;
        }

        try {
            action.get();
            idempotencyService.completeKey(ownerId, idempotencyKey, operation, null);
        } catch (Exception e) {
            idempotencyService.deletePendingKey(ownerId, idempotencyKey);
            throw e;
        }
    }

    /**
     * Tells whether the response type means "no response".
     *
     * <p>Both {@code Void.class} (a generic argument) and {@code void.class} (a literal type) are
     * treated as void so either spelling reaches {@link #executeVoid}.
     *
     * @param type the response type
     * @return {@code true} for {@code Void.class} or {@code void.class}
     */
    private boolean isVoid(Class<?> type) {
        return type == Void.class || type == void.class;
    }
}
