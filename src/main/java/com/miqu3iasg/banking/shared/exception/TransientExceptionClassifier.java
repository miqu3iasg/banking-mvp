package com.miqu3iasg.banking.shared.exception;

import com.miqu3iasg.banking.pix.exception.BoletoAuthenticationException;
import com.miqu3iasg.banking.pix.exception.PixAuthenticationException;
import jakarta.persistence.OptimisticLockException;
import org.springframework.dao.TransientDataAccessException;

/**
 * Classifies exceptions as retryable or non-retryable for transaction retry logic.
 *
 * <p>Retryable exceptions include optimistic lock failures, transient data access exceptions, and
 * PSP authentication exceptions. This class is not meant to be instantiated.
 */
public final class TransientExceptionClassifier {

    private TransientExceptionClassifier() {}

    /**
     * Determines whether the given throwable is retryable.
     *
     * @param t the throwable to classify, never {@code null}
     * @return {@code true} if the exception should be retried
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
     * @param t the throwable to classify, never {@code null}
     * @return {@code true} if the exception should not be retried
     */
    public static boolean isNonRetryable(Throwable t) {
        return !isRetryable(t);
    }
}
