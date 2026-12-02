package com.miqu3iasg.banking.pix.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Micrometer metrics for PIX operations.
 *
 * <p>Records charge creation, payment received, webhook rejection, charge expiration, gateway
 * errors/retries, and EVP key operations.
 */
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@Component
public class PixMetrics {

    /** The Charge Created. */
    private static final String CHARGE_CREATED = "banking.pix.charge.created.total";

    /** The Payment Received. */
    private static final String PAYMENT_RECEIVED = "banking.pix.payment.received.total";

    /** The Webhook Rejected. */
    private static final String WEBHOOK_REJECTED = "banking.pix.webhook.rejected.total";

    /** The Charges Expired. */
    private static final String CHARGES_EXPIRED = "banking.pix.charges.expired.total";

    /** The Gateway Errors. */
    private static final String GATEWAY_ERRORS = "banking.pix.errors.total";

    /** The Gateway Retries. */
    private static final String GATEWAY_RETRIES = "banking.pix.gateway.retries.total";

    /** The Charge Duration. */
    private static final String CHARGE_DURATION = "banking.pix.charge.creation.duration.seconds";

    /** The Gateway Duration. */
    private static final String GATEWAY_DURATION = "banking.pix.gateway.call.duration.seconds";

    /** The Evp Key Created. */
    private static final String EVP_KEY_CREATED = "banking.pix.evp.key.created.total";

    /** The Evp Key Deleted. */
    private static final String EVP_KEY_DELETED = "banking.pix.evp.key.deleted.total";

    /** The Evp Key Listed. */
    private static final String EVP_KEY_LISTED = "banking.pix.evp.key.listed.total";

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

    /**
     * Constructs PixMetrics with the given meter registry.
     *
     * @param registryValue the registryValue.
     */
    public PixMetrics(MeterRegistry registryValue) {
        this.registry = registryValue;
    }

    /**
     * Returns the underlying Micrometer meter registry.
     *
     * @return the meter registry.
     */
    public MeterRegistry getRegistry() {
        return registry;
    }

    /**
     * /** /** Times a PIX charge creation operation end-to-end. / /
     *
     * @param <T> the type parameter T.
     * @param operation the operation to time..
     * @return the timed result.
     */
    public <T> T timeChargeCreation(Supplier<T> operation) {
        var timer =
                Timer.builder(CHARGE_DURATION)
                        .description(
                                "End-to-end latency of PIX charge creation including gateway call")
                        .publishPercentileHistogram()
                        .sla(Duration.ofMillis(500), Duration.ofSeconds(1), Duration.ofSeconds(3))
                        .register(registry);

        try {
            return timer.record(operation);
        } catch (Exception e) {
            recordGatewayError("charge_creation", e.getClass().getSimpleName());
            throw e;
        }
    }

    /**
     * /** /** Wraps an individual Efí Bank API call with timing and error recording. Uses {@link
     * ConcurrentHashMap} to avoid Timer builder allocation on every call. / /
     *
     * @param <T> the type parameter T.
     * @param operation the operation name tag (e.g. "createCharge", "getCharge")..
     * @param supplier the call to time..
     * @return the timed result.
     */
    public <T> T timeGatewayCall(String operation, Supplier<T> supplier) {
        var timer =
                gatewayTimers.computeIfAbsent(
                        operation,
                        op ->
                                Timer.builder(GATEWAY_DURATION)
                                        .description("Latency of individual Efí Bank API calls")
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

    /** Records a successfully created PIX charge. */
    public void recordChargeCreated() {
        Counter.builder(CHARGE_CREATED)
                .description("Total PIX charges successfully created at the provider")
                .tag(TAG_RESULT, "success")
                .register(registry)
                .increment();
    }

    /** Records a successfully processed PIX webhook payment. */
    public void recordPaymentReceived() {
        Counter.builder(PAYMENT_RECEIVED)
                .description("PIX webhook payments successfully processed")
                .register(registry)
                .increment();
    }

    /**
     * Records a rejected PIX webhook call.
     *
     * @param reason the rejection reason
     */
    public void recordWebhookRejected(String reason) {
        Counter.builder(WEBHOOK_REJECTED)
                .description("Webhook calls rejected before processing")
                .tag(TAG_REASON, reason)
                .register(registry)
                .increment();
    }

    /**
     * Records expired PIX charges count.
     *
     * @param count the number of expired charges
     */
    public void recordChargesExpired(int count) {
        if (count > 0) {
            Counter.builder(CHARGES_EXPIRED)
                    .description("Total PIX charges expired by the scheduled job")
                    .register(registry)
                    .increment(count);
        }
    }

    /**
     * Records a PIX gateway error.
     *
     * @param operation the operation tag
     * @param errorClass the exception class name
     */
    public void recordGatewayError(String operation, String errorClass) {
        Counter.builder(GATEWAY_ERRORS)
                .description("Total errors in the PIX gateway layer")
                .tag(TAG_OPERATION, operation)
                .tag("error_class", errorClass)
                .register(registry)
                .increment();
    }

    /**
     * Records a PIX gateway retry attempt.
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

    /** Records a created EVP key. */
    public void recordEvpKeyCreated() {
        Counter.builder(EVP_KEY_CREATED)
                .description("Total EVP (random) PIX keys successfully created at Efí Bank")
                .tag(TAG_RESULT, "success")
                .register(registry)
                .increment();
    }

    /** Records a deleted EVP key. */
    public void recordEvpKeyDeleted() {
        Counter.builder(EVP_KEY_DELETED)
                .description("Total EVP (random) PIX keys successfully deleted at Efí Bank")
                .tag(TAG_RESULT, "success")
                .register(registry)
                .increment();
    }

    /** Records an EVP key list operation. */
    public void recordEvpKeyListed() {
        Counter.builder(EVP_KEY_LISTED)
                .description("Total EVP (random) PIX key list calls successfully completed")
                .tag(TAG_RESULT, "success")
                .register(registry)
                .increment();
    }
}
