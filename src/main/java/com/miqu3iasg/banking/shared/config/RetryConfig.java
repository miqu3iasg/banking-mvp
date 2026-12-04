package com.miqu3iasg.banking.shared.config;

import com.miqu3iasg.banking.account.service.AccountMetrics;
import com.miqu3iasg.banking.pix.exception.BoletoAuthenticationException;
import com.miqu3iasg.banking.pix.exception.PixAuthenticationException;
import com.miqu3iasg.banking.shared.observability.RetryMetrics;
import com.miqu3iasg.banking.transaction.listener.TransactionRetryListener;
import com.miqu3iasg.banking.transaction.service.TransactionMetrics;
import jakarta.persistence.OptimisticLockException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.retry.backoff.ExponentialRandomBackOffPolicy;
import org.springframework.retry.policy.SimpleRetryPolicy;
import org.springframework.retry.support.RetryTemplate;

/**
 * Configures the {@link RetryTemplate} beans used for external calls and lock contention.
 *
 * <p>Two families exist:
 *
 * <ul>
 *   <li>{@code efiPixRetryTemplate} and {@code efiBoletoRetryTemplate} retry only the corresponding
 *       PSP authentication exception. They record no retry metrics.
 *   <li>{@code accountLockRetryTemplate}, {@code depositLockRetryTemplate}, {@code
 *       withdrawalLockRetryTemplate} and {@code transferLockRetryTemplate} retry optimistic-lock
 *       and transient data-access failures, traversing exception causes, and register a {@code
 *       TransactionRetryListener} that records metrics through the account or transaction metrics
 *       bean.
 * </ul>
 *
 * <p>All templates share the policy from {@link RetryProperties}: {@code maxAttempts}, exponential
 * backoff with random jitter, and a maximum interval. Exceptions not listed in a template's map are
 * not retried.
 */
@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(RetryProperties.class)
public class RetryConfig {

    /**
     * Exceptions treated as retryable lock contention. Causes are traversed, so a wrapped instance
     * of any of these still matches.
     */
    private static final Map<Class<? extends Throwable>, Boolean> OPTIMISTIC_LOCK_EXCEPTIONS =
            Map.of(
                    OptimisticLockException.class, true,
                    OptimisticLockingFailureException.class, true,
                    TransientDataAccessException.class, true);

    /** Backoff and attempt settings shared by every template. */
    private final RetryProperties props;

    /** Metric sink for the deposit, withdrawal and transfer lock templates. */
    private final TransactionMetrics transactionMetrics;

    /** Metric sink for the account lock template. */
    private final AccountMetrics accountMetrics;

    /**
     * Retry template for Efí PIX operations.
     *
     * <p>Retries {@code PixAuthenticationException} only; a token or certificate rejection is
     * treated as retryable because the PSP may recover.
     *
     * @return a configured RetryTemplate
     */
    @Bean("efiPixRetryTemplate")
    public RetryTemplate efiPixRetryTemplate() {
        return buildTemplate(Map.of(PixAuthenticationException.class, true), null);
    }

    /**
     * Retry template for Efí Boleto operations.
     *
     * <p>Retries {@code BoletoAuthenticationException} only.
     *
     * @return a configured RetryTemplate
     */
    @Bean("efiBoletoRetryTemplate")
    public RetryTemplate efiBoletoRetryTemplate() {
        return buildTemplate(Map.of(BoletoAuthenticationException.class, true), null);
    }

    /**
     * Retry template for account lock contention.
     *
     * @return a configured RetryTemplate
     */
    @Bean("accountLockRetryTemplate")
    public RetryTemplate accountLockRetryTemplate() {
        return buildLockRetryTemplate(accountMetrics);
    }

    /**
     * Retry template for deposit lock contention.
     *
     * @return a configured RetryTemplate
     */
    @Bean("depositLockRetryTemplate")
    public RetryTemplate depositLockRetryTemplate() {
        return buildLockRetryTemplate(transactionMetrics);
    }

    /**
     * Retry template for withdrawal lock contention.
     *
     * @return a configured RetryTemplate
     */
    @Bean("withdrawalLockRetryTemplate")
    public RetryTemplate withdrawalLockRetryTemplate() {
        return buildLockRetryTemplate(transactionMetrics);
    }

    /**
     * Retry template for transfer lock contention.
     *
     * @return a configured RetryTemplate
     */
    @Bean("transferLockRetryTemplate")
    public RetryTemplate transferLockRetryTemplate() {
        return buildLockRetryTemplate(transactionMetrics);
    }

    /**
     * Builds a template that retries the shared optimistic-lock set and records retry metrics.
     *
     * @param retryMetrics the metric sink for the domain owning the template
     * @return a configured RetryTemplate
     */
    private RetryTemplate buildLockRetryTemplate(RetryMetrics retryMetrics) {
        return buildTemplate(OPTIMISTIC_LOCK_EXCEPTIONS, retryMetrics);
    }

    /**
     * Builds a template from a retryable-exception map, the shared attempt limit and an exponential
     * backoff with jitter.
     *
     * <p>{@code SimpleRetryPolicy} is configured with {@code traverseCauses = true} and a default
     * of {@code false}: an exception is retried only when it, or a cause, is in the map.
     *
     * @param retryableExceptions exception types to retry, mapped to {@code true}
     * @param metrics optional listener sink; when {@code null} no retry listener is registered
     * @return a configured RetryTemplate
     */
    private RetryTemplate buildTemplate(
            Map<Class<? extends Throwable>, Boolean> retryableExceptions, RetryMetrics metrics) {
        SimpleRetryPolicy retryPolicy =
                new SimpleRetryPolicy(
                        props.maxAttempts(),
                        retryableExceptions,
                        /* traverseCauses= */ true,
                        /* defaultValue= */ false);

        ExponentialRandomBackOffPolicy backOff = new ExponentialRandomBackOffPolicy();

        backOff.setInitialInterval(props.baseDelayMs());
        backOff.setMultiplier(props.multiplier());
        backOff.setMaxInterval(props.maxDelayMs());

        RetryTemplate template =
                RetryTemplate.builder().customPolicy(retryPolicy).customBackoff(backOff).build();

        if (metrics != null) {
            template.registerListener(new TransactionRetryListener(metrics, props.maxAttempts()));
        }

        return template;
    }
}
