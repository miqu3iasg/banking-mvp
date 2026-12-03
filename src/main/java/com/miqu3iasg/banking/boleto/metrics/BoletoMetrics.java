package com.miqu3iasg.banking.boleto.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Micrometer metrics for boleto operations.
 *
 * <p>Records issuance, payment received, webhook rejection, boleto expiration, gateway
 * errors/retries, and gateway call duration.
 */
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@Component
public class BoletoMetrics {

    /** The Boleto Issued. */
    private static final String BOLETO_ISSUED = "banking.boleto.issued.total";

    /** The Payment Received. */
    private static final String PAYMENT_RECEIVED = "banking.boleto.payment.received.total";

    /** The Webhook Rejected. */
    private static final String WEBHOOK_REJECTED = "banking.boleto.webhook.rejected.total";

    /** The Boletos Expired. */
    private static final String BOLETOS_EXPIRED = "banking.boleto.expired.total";

    /** The Gateway Errors. */
    private static final String GATEWAY_ERRORS = "banking.boleto.gateway.errors.total";

    /** The Gateway Retries. */
    private static final String GATEWAY_RETRIES = "banking.boleto.gateway.retries.total";

    /** The Gateway Duration. */
    private static final String GATEWAY_DURATION = "banking.boleto.gateway.call.duration.seconds";

    /** The Issuance Duration. */
    private static final String ISSUANCE_DURATION = "banking.boleto.issuance.duration.seconds";

    /** The Tag Operation. */
    private static final String TAG_OPERATION = "operation";

    /** The Tag Result. */
    private static final String TAG_RESULT = "result";

    /** The Tag Reason. */
    private static final String TAG_REASON = "reason";

    /** The Tag Attempt. */
    private static final String TAG_ATTEMPT = "attempt";

    /** The Registry. */
    private final MeterRegistry registry;

    /**
     * The gatewayTimers.
     *
     * @return the result.
     */
    private final ConcurrentHashMap<String, Timer> gatewayTimers = new ConcurrentHashMap<>();

    /** The Issuance Timer. */
    private final Timer issuanceTimer;

    /**
     * Constructs BoletoMetrics with the given meter registry.
     *
     * @param registryValue the registryValue.
     */
    public BoletoMetrics(MeterRegistry registryValue) {
        this.registry = registryValue;
        this.issuanceTimer =
                Timer.builder(ISSUANCE_DURATION)
                        .description("End-to-end latency of boleto issuance gateway call")
                        .publishPercentileHistogram()
                        .sla(Duration.ofMillis(500), Duration.ofSeconds(2), Duration.ofSeconds(5))
                        .register(registryValue);
    }

    /**
     * /** /** Wraps an individual Efí Bank Cobranças API call with timing and error recording. Uses
     * {@link ConcurrentHashMap} to avoid Timer builder allocation on every call. / /
     *
     * @param <T> the type parameter T.
     * @param operation the operation name tag..
     * @param supplier the call to time..
     * @return the timed result.
     */
    public <T> T timeGatewayCall(String operation, Supplier<T> supplier) {
        var timer =
                gatewayTimers.computeIfAbsent(
                        operation,
                        op ->
                                Timer.builder(GATEWAY_DURATION)
                                        .description(
                                                "Latency of individual Efí Bank Cobranças API calls")
                                        .tag(TAG_OPERATION, op)
                                        .publishPercentileHistogram()
                                        .sla(
                                                Duration.ofMillis(200),
                                                Duration.ofMillis(500),
                                                Duration.ofSeconds(2))
                                        .register(registry));

        try {
            return timer.record(supplier);
        } catch (Exception e) {
            recordGatewayError(operation, e.getClass().getSimpleName());
            throw e;
        }
    }

    /**
     * /** /** Times a boleto issuance operation. / /
     *
     * @param <T> the type parameter T.
     * @param supplier the operation to time..
     * @return the timed result.
     */
    public <T> T timeBoletoIssuance(Supplier<T> supplier) {
        return issuanceTimer.record(supplier);
    }

    /** Records a successfully issued boleto. */
    public void recordBoletoIssued() {
        Counter.builder(BOLETO_ISSUED)
                .description("Total boletos successfully issued at the provider")
                .tag(TAG_RESULT, "success")
                .register(registry)
                .increment();
    }

    /** Records a successfully processed boleto webhook payment. */
    public void recordPaymentReceived() {
        Counter.builder(PAYMENT_RECEIVED)
                .description("Boleto webhook payments successfully processed")
                .register(registry)
                .increment();
    }

    /**
     * Records a rejected boleto webhook call.
     *
     * @param reason the rejection reason
     */
    public void recordWebhookRejected(String reason) {
        Counter.builder(WEBHOOK_REJECTED)
                .description("Boleto webhook calls rejected before processing")
                .tag(TAG_REASON, reason)
                .register(registry)
                .increment();
    }

    /**
     * Records expired boletos count.
     *
     * @param count the number of expired boletos
     */
    public void recordBoletosExpired(int count) {
        if (count > 0) {
            Counter.builder(BOLETOS_EXPIRED)
                    .description("Total boletos expired by the scheduled job")
                    .register(registry)
                    .increment(count);
        }
    }

    /**
     * Records a boleto gateway error.
     *
     * @param operation the operation tag
     * @param errorClass the exception class name
     */
    public void recordGatewayError(String operation, String errorClass) {
        Counter.builder(GATEWAY_ERRORS)
                .description("Total errors in the boleto gateway layer")
                .tag(TAG_OPERATION, operation)
                .tag("error_class", errorClass)
                .register(registry)
                .increment();
    }

    /**
     * Records a boleto gateway retry attempt.
     *
     * @param operation the operation tag
     * @param attempt the attempt number
     */
    public void recordGatewayRetry(String operation, int attempt) {
        Counter.builder(GATEWAY_RETRIES)
                .description("Total retry attempts on transient Efí Bank errors")
                .tag(TAG_OPERATION, operation)
                .tag(TAG_ATTEMPT, String.valueOf(attempt))
                .register(registry)
                .increment();
    }
}
