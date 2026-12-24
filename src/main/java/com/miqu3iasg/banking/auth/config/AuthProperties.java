package com.miqu3iasg.banking.auth.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Class AuthProperties. */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "auth")
public class AuthProperties {

    /** The Jwt. */
    private Jwt jwt = new Jwt();

    /** The Password. */
    private Password password = new Password();

    /** The Lockout. */
    private Lockout lockout = new Lockout();

    /** The Rate Limit. */
    private RateLimit rateLimit = new RateLimit();

    /** The Session. */
    private Session session = new Session();

    /** The Mfa. */
    private Mfa mfa = new Mfa();

    /** The Redis. */
    private Redis redis = new Redis();

    /** The Email. */
    private Email email = new Email();

    /** The Cors. */
    private Cors cors = new Cors();

    /** The Security. */
    private Security security = new Security();

    public Jwt getJwt() {
        return jwt;
    }

    public Password getPassword() {
        return password;
    }

    public Lockout getLockout() {
        return lockout;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public Session getSession() {
        return session;
    }

    public Mfa getMfa() {
        return mfa;
    }

    public Redis getRedis() {
        return redis;
    }

    public Email getEmail() {
        return email;
    }

    public Cors getCors() {
        return cors;
    }

    public Security getSecurity() {
        return security;
    }

    @Getter
    @Setter
    public static class Jwt {
        /** The Min. */
        @Min(300)
        @Max(86400)
        private int accessTokenExpirySeconds = 900;

        /** The Min. */
        @Min(3600)
        @Max(604800)
        private int refreshTokenExpirySeconds = 604800;

        /** The Min. */
        @Min(2048)
        private int keySize = 4096;

        /** The publicKeyPath. */
        private String publicKeyPath;

        /** The privateKeyPath. */
        private String privateKeyPath;

        /** The issuer. */
        private String issuer = "banking-mvp";

        /** The audience. */
        private String audience = "banking-mvp-api";
    }

    @Getter
    @Setter
    public static class Password {
        /** The Min. */
        @Min(8)
        @Max(128)
        private int minLength = 12;

        /** The Min. */
        @Min(1)
        @Max(10)
        private int historyCount = 10;

        /** The Min. */
        @Min(86400)
        @Max(7776000)
        private int expiryDays = 90;

        /** The requireUppercase. */
        private boolean requireUppercase = true;

        /** The requireLowercase. */
        private boolean requireLowercase = true;

        /** The requireDigit. */
        private boolean requireDigit = true;

        /** The requireSpecial. */
        private boolean requireSpecial = true;

        /** The Min. */
        @Min(1)
        @Max(3)
        private int minSpecialChars = 1;

        /** The checkHaveIBeenPwned. */
        private boolean checkHaveIBeenPwned = false;

        /** The hibpFailClosed. */
        private boolean hibpFailClosed = true;
    }

    @Getter
    @Setter
    public static class Lockout {
        /** The Min. */
        @Min(3)
        @Max(10)
        private int maxFailedAttempts = 5;

        /** The Min. */
        @Min(60)
        @Max(86400)
        private long initialLockoutSeconds = 300;

        /** The Min. */
        @Min(60)
        @Max(604800)
        private long maxLockoutSeconds = 86400;

        /** The lockoutMultiplier. */
        private double lockoutMultiplier = 2.0;
    }

    @Getter
    @Setter
    public static class RateLimit {
        /** The Min. */
        @Min(10)
        @Max(10000)
        private int requestsPerMinute = 100;

        /** The Min. */
        @Min(10)
        @Max(1000)
        private int loginRequestsPerMinute = 10;

        /** The Min. */
        @Min(5)
        @Max(100)
        private int passwordResetPerHour = 5;

        /** The Min. */
        @Min(10)
        @Max(1000)
        private int financialRequestsPerMinute = 60;
    }

    @Getter
    @Setter
    public static class Session {
        /** The Min. */
        @Min(1)
        @Max(10)
        private int maxConcurrentSessions = 5;

        /** The Min. */
        @Min(300)
        @Max(86400)
        private int idleTimeoutSeconds = 1800;
    }

    @Getter
    @Setter
    public static class Mfa {
        /** The Min. */
        @Min(30)
        @Max(300)
        private int totpWindowSeconds = 30;

        /** The Min. */
        @Min(1)
        @Max(3)
        private int totpTolerance = 1;

        /** The Min. */
        @Min(6)
        @Max(16)
        private int backupCodeCount = 8;

        /** The Min. */
        @Min(8)
        @Max(16)
        private int backupCodeLength = 10;

        /** The issuer. */
        private String issuer = "BankingMVP";
    }

    @Getter
    @Setter
    public static class Redis {
        /** The Min. */
        @Min(1)
        @Max(10)
        private int timeoutSeconds = 2;

        /** The failOpen. */
        private boolean failOpen = false;
    }

    @Getter
    @Setter
    public static class Email {
        /** The enabled. */
        private boolean enabled = true;

        /** The resendCooldownMinutes. */
        private int resendCooldownMinutes = 5;

        /** The Min. */
        @Min(1)
        @Max(24)
        private int maxResendAttempts = 3;
    }

    @Getter
    @Setter
    public static class Cors {
        /**
         * Allowed CORS origins for production.
         *
         * <p><b>Production constraint:</b> {@code allowed-origins} must not combine wildcard
         * patterns (e.g. {@code *} or {@code *.example.com}) with {@code allowCredentials=true}.
         * When credentials are enabled, each origin must be explicitly listed. A wildcard origin
         * with credentials is rejected by browsers and is a security risk.
         */
        private List<String> allowedOrigins =
                List.of("http://localhost:3000", "http://localhost:8080");
    }

    @Getter
    @Setter
    public static class Security {
        /**
         * Trusted proxy IP addresses for {@code X-Forwarded-For} header validation.
         *
         * <p><b>Production requirement:</b> This list must contain the actual IP addresses of
         * reverse proxies/load balancers in front of the application. When empty (the default),
         * {@code request.getRemoteAddr()} is always used as the client IP, which is safe by default
         * but does not account for proxy forwarding. In production behind a proxy, list the proxy
         * IPs here so that {@code X-Forwarded-For} is honored only from trusted sources.
         */
        private List<String> trustedProxyIps = List.of();

        /** The publicPaths. */
        private List<String> publicPaths =
                List.of(
                        "/api/v1/auth/login",
                        "/api/v1/auth/register",
                        "/api/v1/auth/password/reset",
                        "/api/v1/auth/password/reset/confirm",
                        "/api/v1/auth/mfa/verify",
                        "/api/v1/public/**",
                        "/v1/boleto/webhook/**",
                        "/v1/pix/webhook/**",
                        "/actuator/health",
                        "/actuator/info",
                        "/swagger-ui/**",
                        "/v3/api-docs/**");

        /** The webhookSignatureRequired. */
        private boolean webhookSignatureRequired = false;

        /** The webhookSignatureHeader. */
        private String webhookSignatureHeader = "X-Efi-Signature";

        /**
         * The HMAC-SHA256 shared secret used to validate PIX and boleto webhook signatures.
         *
         * <p>When {@link #webhookSignatureRequired} is {@code true}, incoming webhook requests must
         * carry an {@code X-Efi-Signature} header whose value is the hex-encoded HMAC-SHA256 of the
         * raw request body computed with this secret. The secret must be shared between this
         * application and Efí Bank and must never be committed to version control.
         */
        private String webhookSignatureSecret = "";
    }
}
