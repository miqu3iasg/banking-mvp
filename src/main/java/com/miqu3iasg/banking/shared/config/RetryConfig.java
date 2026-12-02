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
 * Configures RetryTemplate beans for different domains and operations.
 *
 * <p>Provides retry templates for Efí Pix, Efí Boleto, account lock contention, deposit lock
 * contention, withdrawal lock contention, and transfer lock contention. Each template uses
 * exponential backoff with jitter.
 */
@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(RetryProperties.class)
public class RetryConfig {

    /** The OPTIMISTIC_LOCK_EXCEPTIONS. */
    private static final Map<Class<? extends Throwable>, Boolean> OPTIMISTIC_LOCK_EXCEPTIONS =
            Map.of(
                    OptimisticLockException.class, true,
                    OptimisticLockingFailureException.class, true,
                    TransientDataAccessException.class, true);

    /** The Props. */
    private final RetryProperties props;

    /** The Transaction Metrics. */
    private final TransactionMetrics transactionMetrics;

    /** The Account Metrics. */
    private final AccountMetrics accountMetrics;

    /**
     * Retry template for Efí Pix operations.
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

    private RetryTemplate buildLockRetryTemplate(RetryMetrics retryMetrics) {
        return buildTemplate(OPTIMISTIC_LOCK_EXCEPTIONS, retryMetrics);
    }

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
