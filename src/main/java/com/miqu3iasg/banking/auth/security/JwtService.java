package com.miqu3iasg.banking.auth.security;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import com.miqu3iasg.banking.auth.domain.AccountStatus;
import com.miqu3iasg.banking.auth.exception.AuthFaultCode;
import com.miqu3iasg.banking.auth.exception.TokenException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.UnsupportedJwtException;
import jakarta.annotation.PostConstruct;
import java.security.KeyPair;
import java.security.PublicKey;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * JWT token generation, parsing, validation, and blacklisting.
 *
 * <p>Uses RS256 asymmetric signatures with rotating RSA key pairs (4096-bit). Each token includes a
 * Key ID ({@code kid} header) identifying the signing key. During key rotation, the previous key
 * pair remains valid for an overlap window, allowing tokens signed with the old key to validate
 * until they expire.
 *
 * <p>Token validation checks:
 *
 * <ul>
 *   <li>Signature validity (current and previous public keys)
 *   <li>Expiration ({@code exp} claim)
 *   <li>Issuer and audience claims
 *   <li>JWT ID ({@code jti}) against Redis blacklist (fail-closed)
 * </ul>
 *
 * <p>Blacklisting is used for logout and token revocation. The {@code jti} is stored in Redis with
 * a TTL matching the token's remaining lifetime. If Redis is unavailable, validation fails closed
 * (rejects the token).
 */
@Service
public class JwtService {

    /** Logger for JWT operations. */
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(JwtService.class);

    /** Provides current and previous RSA key pairs for signature verification. */
    private final JwtKeyProvider keyProvider;

    /** JWT configuration (issuer, audience, expiry). */
    private final AuthProperties authProperties;

    /** Redis-backed token blacklist (fail-closed). */
    private final com.miqu3iasg.banking.auth.config.RedisConfig.TokenBlacklistService
            tokenBlacklistService;

    /** Parser for tokens signed with the current private key. */
    private volatile JwtParser currentParser;

    /** Parser for tokens signed with the previous private key (during rotation overlap). */
    private volatile JwtParser previousParser;

    public JwtService(
            JwtKeyProvider keyProviderValue,
            AuthProperties authPropertiesValue,
            com.miqu3iasg.banking.auth.config.RedisConfig.TokenBlacklistService
                    tokenBlacklistServiceValue) {
        this.keyProvider = keyProviderValue;
        this.authProperties = authPropertiesValue;
        this.tokenBlacklistService = tokenBlacklistServiceValue;
    }

    @PostConstruct
    public void init() {
        currentParser = buildParser(keyProvider.getPublicKey());
        rebuildPreviousParser();
    }

    /**
     * Builds a JWT parser configured with the given public key and required claims validation.
     *
     * @param publicKey the RSA public key to verify signatures
     * @return a configured JwtParser
     */
    private JwtParser buildParser(PublicKey publicKey) {
        return Jwts.parser()
                .verifyWith(publicKey)
                .requireAudience(authProperties.getJwt().getAudience())
                .requireIssuer(authProperties.getJwt().getIssuer())
                .build();
    }

    /**
     * Rebuilds the previous-key parser after key rotation. Called during initialization and after
     * each rotation to maintain validation capability for tokens signed with the old key.
     */
    private void rebuildPreviousParser() {
        KeyPair previousKey = keyProvider.getPreviousKeyPair();
        if (previousKey != null) {
            previousParser = buildParser(previousKey.getPublic());
        } else {
            previousParser = null;
        }
    }

    /**
     * Generates a signed RS256 access token.
     *
     * <p>Claims included: {@code sub} (user ID), {@code email}, {@code roles} (list), {@code
     * status}, {@code iss}, {@code aud}, {@code iat}, {@code exp}, {@code jti}. The {@code kid}
     * header identifies the signing key.
     *
     * @param userId the user's UUID
     * @param email the user's email
     * @param roles the user's role names
     * @param additionalClaims optional extra claims to include
     * @param status the user's account status
     * @return a compact JWT string
     */
    public String generateAccessToken(
            UUID userId,
            String email,
            Set<String> roles,
            Map<String, Object> additionalClaims,
            AccountStatus status) {
        Instant now = Instant.now();

        Instant expiry = now.plusSeconds(authProperties.getJwt().getAccessTokenExpirySeconds());

        String keyId = keyProvider.getKeyId();

        String jti = UUID.randomUUID().toString();

        JwtBuilder builder =
                Jwts.builder()
                        .id(jti)
                        .subject(userId.toString())
                        .claim("email", email)
                        .claim("roles", new ArrayList<>(roles))
                        .claim("status", status != null ? status.name() : "ACTIVE")
                        .issuer(authProperties.getJwt().getIssuer())
                        .audience()
                        .add(authProperties.getJwt().getAudience())
                        .and()
                        .issuedAt(Date.from(now))
                        .expiration(Date.from(expiry));

        builder.header().add("kid", keyId).and();

        if (additionalClaims != null) {
            additionalClaims.forEach(builder::claim);
        }

        return builder.signWith(keyProvider.getPrivateKey()).compact();
    }

    /**
     * Parses and validates a JWT token, trying the current key first, then the previous key
     * (rotation overlap).
     *
     * <p>When falling back to the previous key, the token's {@code iat} claim is checked against
     * the rotation timestamp. Tokens issued after rotation but signed with the previous key are
     * rejected, preventing a compromised previous key from forging valid tokens indefinitely.
     *
     * @param token the compact JWT string
     * @return the parsed claims
     * @throws TokenException if the token is invalid, expired, or malformed
     */
    public Claims parseToken(String token) {
        Claims claims = tryParse(currentParser, token);
        if (claims == null && previousParser != null) {
            claims = tryParse(previousParser, token);
            if (claims != null && !keyProvider.isKeyFromRotation(claims.getIssuedAt().getTime())) {
                // Token was issued after rotation but signed with the previous key - reject it
                claims = null;
            }
        }
        if (claims == null) {
            throw new TokenException(AuthFaultCode.AUTH_007);
        }
        return claims;
    }

    /**
     * Attempts to parse a token with a specific parser. Returns {@code null} on signature/malformed
     * errors (to allow fallback to previous parser), throws on expiration.
     *
     * @param parser the JWT parser to use
     * @param token the token string
     * @return claims if valid, {@code null} if signature invalid
     * @throws TokenException if token is expired
     */
    private Claims tryParse(JwtParser parser, String token) {
        try {
            return parser.parseSignedClaims(token).getPayload();
        } catch (ExpiredJwtException e) {
            LOG.debug("JWT token expired: {}", e.getMessage());
            throw new TokenException(AuthFaultCode.TOKEN_REVOKED, e);
        } catch (SecurityException
                | MalformedJwtException
                | UnsupportedJwtException
                | IllegalArgumentException e) {
            LOG.warn("Invalid JWT token: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Validates a JWT token: verifies signature, expiration, claims, and checks the blacklist.
     *
     * <p>Fails closed: if Redis is unavailable, {@link
     * com.miqu3iasg.banking.auth.config.RedisConfig.TokenBlacklistService#isBlacklisted} throws and
     * validation returns {@code false}.
     *
     * @param token the JWT string
     * @return {@code true} if valid and not blacklisted
     */
    public boolean validateToken(String token) {
        try {
            Claims claims = parseToken(token);

            String jti = claims.getId();

            if (tokenBlacklistService.isBlacklisted(jti)) {
                LOG.debug("Token is blacklisted: {}", jti);
                return false;
            }

            return true;
        } catch (TokenException e) {
            return false;
        }
    }

    /**
     * Adds a token's JWT ID to the Redis blacklist with a TTL matching the token's remaining
     * lifetime. Used on logout and admin revocation.
     *
     * @param token the JWT string
     * @param remainingTtlSeconds seconds until the token expires naturally
     */
    public void blacklistToken(String token, long remainingTtlSeconds) {
        try {
            Claims claims = parseToken(token);

            String jti = claims.getId();
            if (jti != null) {
                tokenBlacklistService.blacklistToken(
                        jti, java.time.Duration.ofSeconds(remainingTtlSeconds));
                LOG.debug("Token blacklisted: {}", jti);
            }
        } catch (Exception e) {
            LOG.warn("Failed to blacklist token", e);
        }
    }

    /**
     * Extracts the user ID ({@code sub} claim) from a token.
     *
     * @param token the JWT string
     * @return the user UUID
     */
    public UUID getUserIdFromToken(String token) {
        Claims claims = parseToken(token);

        return UUID.fromString(claims.getSubject());
    }

    /**
     * Extracts the email claim from a token.
     *
     * @param token the JWT string
     * @return the email string
     */
    public String getEmailFromToken(String token) {
        Claims claims = parseToken(token);

        return claims.get("email", String.class);
    }

    /**
     * Extracts the roles claim from a token.
     *
     * @param token the JWT string
     * @return set of role names, empty if missing
     */
    @SuppressWarnings("unchecked")
    public Set<String> getRolesFromToken(String token) {
        Claims claims = parseToken(token);
        List<String> roles = claims.get("roles", List.class);
        return roles != null ? new HashSet<>(roles) : Collections.emptySet();
    }

    /**
     * Extracts the account status claim from a token.
     *
     * @param token the JWT string
     * @return the account status, defaults to ACTIVE if missing or invalid
     */
    public AccountStatus getStatusFromToken(String token) {
        Claims claims = parseToken(token);

        String status = claims.get("status", String.class);
        if (status != null) {
            try {
                return AccountStatus.valueOf(status);
            } catch (IllegalArgumentException e) {
                return AccountStatus.ACTIVE;
            }
        }
        return AccountStatus.ACTIVE;
    }

    /**
     * Extracts the JWT ID ({@code jti} claim) from a token.
     *
     * @param token the JWT string
     * @return the JWT ID
     */
    public String getJtiFromToken(String token) {
        Claims claims = parseToken(token);

        return claims.getId();
    }

    /**
     * Extracts the expiration timestamp from a token.
     *
     * @param token the JWT string
     * @return the expiration instant
     */
    public Instant getExpirationFromToken(String token) {
        Claims claims = parseToken(token);

        return claims.getExpiration().toInstant();
    }

    /**
     * Rebuilds both parsers after a key rotation. Called by {@link JwtKeyProvider#rotateKeys()} via
     * event listener.
     */
    public void rotateParser() {
        currentParser = buildParser(keyProvider.getPublicKey());
        rebuildPreviousParser();
        LOG.info("JWT parser rebuilt with new public key after key rotation");
    }

    /**
     * Calculates remaining TTL in seconds for a token.
     *
     * @param token the JWT string
     * @return seconds until expiration, 0 if already expired
     */
    public long getRemainingTtlSeconds(String token) {
        Instant expiration = getExpirationFromToken(token);

        Instant now = Instant.now();

        return Math.max(0, expiration.getEpochSecond() - now.getEpochSecond());
    }
}
