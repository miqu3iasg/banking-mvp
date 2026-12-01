package com.miqu3iasg.banking.auth.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Micrometer metrics for authentication operations.
 *
 * <p>Records login, registration, token, MFA, API key, lockout, and rate limiting metrics.
 */
@Component
public class AuthMetrics {

    /** The Login Attempts. */
    private static final String LOGIN_ATTEMPTS = "banking.auth.login.attempts.total";

    /** The Login Successes. */
    private static final String LOGIN_SUCCESSES = "banking.auth.login.successes.total";

    /** The Login Failures. */
    private static final String LOGIN_FAILURES = "banking.auth.login.failures.total";

    /** The Registrations. */
    private static final String REGISTRATIONS = "banking.auth.registrations.total";

    /** The Token Refreshes. */
    private static final String TOKEN_REFRESHES = "banking.auth.token.refreshes.total";

    /** The Mfa Challenges. */
    private static final String MFA_CHALLENGES = "banking.auth.mfa.challenges.total";

    /** The Mfa Successes. */
    private static final String MFA_SUCCESSES = "banking.auth.mfa.successes.total";

    /** The Mfa Failures. */
    private static final String MFA_FAILURES = "banking.auth.mfa.failures.total";

    /** The Key Created. */
    private static final String API_KEY_CREATED = "banking.auth.api-key.created.total";

    /** The Key Used. */
    private static final String API_KEY_USED = "banking.auth.api-key.used.total";

    /** The Lockouts. */
    private static final String LOCKOUTS = "banking.auth.lockouts.total";

    /** The Rate Limited. */
    private static final String RATE_LIMITED = "banking.auth.rate-limited.total";

    /** The Login Duration. */
    private static final String LOGIN_DURATION = "banking.auth.login.duration.seconds";

    /** The Tag Result. */
    private static final String TAG_RESULT = "result";

    /** The Tag Method. */
    private static final String TAG_METHOD = "method";

    /** The Tag Error Code. */
    private static final String TAG_ERROR_CODE = "error_code";

    /** The Result Success. */
    private static final String RESULT_SUCCESS = "success";

    /** The Result Failure. */
    private static final String RESULT_FAILURE = "failure";

    /** The Registry. */
    private final MeterRegistry registry;

    /**
     * Constructs AuthMetrics with the given meter registry.
     *
     * @param registry the Micrometer meter registry, never {@code null}
     */
    public AuthMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /**
     * Records a login attempt.
     *
     * @param result {@code success} or {@code failure}
     */
    public void recordLoginAttempt(String result) {
        Counter.builder(LOGIN_ATTEMPTS)
                .description("Total number of login attempts")
                .tag(TAG_RESULT, result)
                .register(registry)
                .increment();
    }

    /**
     * Records a login failure.
     *
     * @param errorCode the failure error code
     */
    public void recordLoginFailure(String errorCode) {
        Counter.builder(LOGIN_FAILURES)
                .description("Total number of failed login attempts")
                .tag(TAG_ERROR_CODE, errorCode)
                .register(registry)
                .increment();
    }

    /** Records a login success. */
    public void recordLoginSuccess() {
        Counter.builder(LOGIN_SUCCESSES)
                .description("Total number of successful login attempts")
                .tag(TAG_RESULT, RESULT_SUCCESS)
                .register(registry)
                .increment();
    }

    /** Records a registration. */
    public void recordRegistration() {
        Counter.builder(REGISTRATIONS)
                .description("Total number of user registrations")
                .register(registry)
                .increment();
    }

    /** Records a token refresh. */
    public void recordTokenRefresh() {
        Counter.builder(TOKEN_REFRESHES)
                .description("Total number of token refreshes")
                .register(registry)
                .increment();
    }

    /** Records an MFA failure. */
    public void recordMfaFailure() {
        Counter.builder(MFA_FAILURES)
                .description("Total number of MFA failures")
                .register(registry)
                .increment();
    }

    /** Records an MFA success. */
    public void recordMfaSuccess() {
        Counter.builder(MFA_SUCCESSES)
                .description("Total number of MFA successes")
                .register(registry)
                .increment();
    }

    /**
     * Records an MFA challenge.
     *
     * @param result {@code success} or {@code failure}
     */
    public void recordMfaChallenge(String result) {
        Counter.builder(MFA_CHALLENGES)
                .description("Total number of MFA challenges")
                .tag(TAG_RESULT, result)
                .register(registry)
                .increment();
    }

    /** Records an API key creation. */
    public void recordApiKeyCreated() {
        Counter.builder(API_KEY_CREATED)
                .description("Total number of API keys created")
                .register(registry)
                .increment();
    }

    /** Records an API key usage. */
    public void recordApiKeyUsed() {
        Counter.builder(API_KEY_USED)
                .description("Total number of API key usages")
                .register(registry)
                .increment();
    }

    /** Records a lockout. */
    public void recordLockout() {
        Counter.builder(LOCKOUTS)
                .description("Total number of account lockouts")
                .register(registry)
                .increment();
    }

    /**
     * Records a rate-limited request.
     *
     * @param method the HTTP method
     */
    public void recordRateLimited(String method) {
        Counter.builder(RATE_LIMITED)
                .description("Total number of rate-limited requests")
                .tag(TAG_METHOD, method)
                .register(registry)
                .increment();
    }

    /**
     * Times a login operation.
     *
     * @param operation the operation to time
     * @param <T> the result type
     * @return the result of the operation
     */
    public <T> T timeLogin(Supplier<T> operation) {
        Timer timer =
                Timer.builder(LOGIN_DURATION)
                        .description("Time taken to process a login")
                        .publishPercentileHistogram()
                        .sla(Duration.ofMillis(100), Duration.ofMillis(500), Duration.ofSeconds(1))
                        .register(registry);

        try {
            return timer.record(operation);
        } catch (Exception e) {
            recordLoginAttempt(RESULT_FAILURE);
            throw e;
        }
    }

    private void recordError(String errorCode) {
        Counter.builder("banking.auth.errors.total")
                .description("Total number of auth operation errors")
                .tag(TAG_ERROR_CODE, errorCode)
                .register(registry)
                .increment();
    }
}
