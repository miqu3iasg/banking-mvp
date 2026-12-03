package com.miqu3iasg.banking.shared.exception;

import com.miqu3iasg.banking.pix.exception.BoletoAuthenticationException;
import com.miqu3iasg.banking.pix.exception.PixAuthenticationException;
import jakarta.persistence.OptimisticLockException;
import org.springframework.dao.TransientDataAccessException;

/**
 * Classifies exceptions as retryable or non-retryable for the retry listeners and retry state used
 * by transfers, PIX/boleto gateway calls and account-id generation.
 *
 * <p>Classification is type-only: no message, cause or HTTP status is inspected. The retryable
 * types are {@link OptimisticLockException}, {@link TransientDataAccessException}, and the PSP
 * authentication exceptions {@link BoletoAuthenticationException} and {@link
 * PixAuthenticationException}, which the Efí gateways raise after a {@code 401} evicts the cached
 * OAuth token so the next attempt acquires a fresh one.
 *
 * <p>This class is the reason {@code shared} imports {@code pix.exception}; the coupling exists so
 * every retry decision in the codebase follows one rule set. Not instantiable.
 */
public final class TransientExceptionClassifier {

    private TransientExceptionClassifier() {}

    /**
     * Determines whether the given throwable is retryable.
     *
     * <p>Returns {@code true} only for the four types listed on the class.
     *
     * @param t the throwable to classify, never {@code null}
     * @return {@code true} if the caller should retry the failed operation
     */
    public static boolean isRetryable(Throwable t) {
        return t instanceof OptimisticLockException
                || t instanceof TransientDataAccessException
                || t instanceof BoletoAuthenticationException
                || t instanceof PixAuthenticationException;
    }

    /**
     * Determines whether the given throwable is non-retryable.
     *
     * <p>Exact negation of {@link #isRetryable(Throwable)}; {@code AccountIdRetryState} uses it as
     * {@code RetryState#rollbackFor}, where {@code true} makes the retry policy give up.
     *
     * @param t the throwable to classify, never {@code null}
     * @return {@code true} if the caller must not retry
     */
    public static boolean isNonRetryable(Throwable t) {
        return !isRetryable(t);
    }
}
