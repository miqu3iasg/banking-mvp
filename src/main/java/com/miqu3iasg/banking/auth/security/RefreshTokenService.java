package com.miqu3iasg.banking.auth.security;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import com.miqu3iasg.banking.auth.domain.RefreshToken;
import com.miqu3iasg.banking.auth.exception.AuthFaultCode;
import com.miqu3iasg.banking.auth.exception.TokenException;
import com.miqu3iasg.banking.auth.repository.RefreshTokenRepository;
import com.miqu3iasg.banking.auth.service.HashingService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh token lifecycle management with token family rotation and theft detection.
 *
 * <p>Each user session gets a token family (identified by {@code familyId}). On every use, the
 * current token is revoked and a new token is issued in the same family (rotation). This prevents
 * token replay and enables theft detection:
 *
 * <ul>
 *   <li>If an attacker steals a refresh token and uses it, the legitimate user's next rotation will
 *       find an active token in the same family — triggering family-wide revocation ({@code
 *       AUTH_010}).
 *   <li>Rotation uses {@code REPEATABLE_READ} isolation with pessimistic locking to prevent
 *       concurrent rotation races.
 * </ul>
 *
 * <p>Tokens are stored as SHA-256 hashes (via {@link HashingService#hashToken}). Raw tokens are
 * never persisted. TTL and max concurrent sessions are configurable via {@code auth.jwt} and {@code
 * auth.session} properties.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    /** Revocation reason: normal rotation. */
    private static final String REVOKE_REASON_ROTATION = "ROTATION";

    /** Revocation reason: token reuse detected (theft). */
    private static final String REVOKE_REASON_FAMILY_REUSE = "FAMILY_REUSE";

    /** Revocation reason: family attack detected (all family tokens revoked). */
    private static final String REVOKE_REASON_FAMILY_ATTACK = "FAMILY_REUSE_DETECTED";

    /** Repository for refresh token persistence. */
    private final RefreshTokenRepository refreshTokenRepository;

    /** JWT/session configuration. */
    private final AuthProperties authProperties;

    /** Hashing service for token hashing and secure token generation. */
    private final HashingService hashingService;

    @Transactional
    public RefreshTokenCreationResult createRefreshToken(
            UUID userId, String ipHash, String userAgentHash, String deviceFingerprint) {

        String rawToken = hashingService.generateSecureToken();

        String tokenHash = hashingService.hashToken(rawToken);

        UUID familyId = UUID.randomUUID();

        Instant expiresAt =
                Instant.now().plusSeconds(authProperties.getJwt().getRefreshTokenExpirySeconds());

        RefreshToken entity =
                RefreshToken.builder()
                        .tokenHash(tokenHash) // persisted field is the HASH
                        .userId(userId)
                        .familyId(familyId)
                        .ipHash(ipHash)
                        .userAgentHash(userAgentHash)
                        .deviceFingerprint(deviceFingerprint)
                        .expiresAt(expiresAt)
                        .createdFromIpHash(ipHash)
                        .build();

        entity = refreshTokenRepository.save(entity);

        log.debug("Created refresh token family {} for user {}", familyId, userId);

        return new RefreshTokenCreationResult(entity, rawToken);
    }

    /**
     * Rotates a refresh token: revokes the current token and issues a new one in the same family.
     *
     * <p>Uses pessimistic locking ({@code REPEATABLE_READ}) to prevent concurrent rotation. Detects
     * token theft by checking for other active tokens in the same family — if found, revokes the
     * entire family and throws {@code AUTH_010}.
     *
     * @param currentToken the token being rotated (must be valid and not revoked)
     * @param ipHash current request IP hash
     * @param userAgentHash current request user agent hash
     * @return the new refresh token entity
     * @throws TokenException if token is invalid, revoked, or theft detected ({@code AUTH_010})
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public RefreshToken rotateRefreshToken(
            RefreshToken currentToken, String ipHash, String userAgentHash) {

        // Acquire a pessimistic lock on the row to prevent concurrent rotation.
        RefreshToken locked =
                refreshTokenRepository
                        .findByIdForUpdate(currentToken.getId())
                        .orElseThrow(() -> new TokenException(AuthFaultCode.AUTH_007));

        if (!locked.isValid()) {
            throw new TokenException(AuthFaultCode.AUTH_007);
        }

        // Detect token theft: if another active token exists in the same family,
        // an attacker is replaying a previously-issued (and already-rotated) token.
        List<RefreshToken> otherFamilyTokens =
                refreshTokenRepository.findActiveTokensInFamily(
                        locked.getFamilyId(), locked.getId(), Instant.now());

        if (!otherFamilyTokens.isEmpty()) {
            log.warn(
                    "Token theft detected — revoking family {} for user {}",
                    locked.getFamilyId(),
                    locked.getUserId());

            refreshTokenRepository.revokeFamilyTokens(
                    locked.getFamilyId(), Instant.now(), REVOKE_REASON_FAMILY_ATTACK);

            locked.setRevoked(true);
            locked.setRevokedAt(Instant.now());
            locked.setRevokedReason(REVOKE_REASON_FAMILY_REUSE);
            refreshTokenRepository.save(locked);

            throw new TokenException(AuthFaultCode.AUTH_010);
        }

        // Revoke the consumed token.
        locked.setRevoked(true);
        locked.setRevokedAt(Instant.now());
        locked.setRevokedReason(REVOKE_REASON_ROTATION);
        refreshTokenRepository.save(locked);

        // Issue the new token in the same family.
        RefreshTokenCreationResult newResult =
                createRefreshTokenInFamily(
                        locked.getUserId(),
                        locked.getFamilyId(),
                        locked.getCreatedFromIpHash(),
                        ipHash,
                        userAgentHash,
                        locked.getDeviceFingerprint());

        // Link old → new for audit chain.
        locked.setReplacedByTokenId(newResult.entity().getId());
        refreshTokenRepository.save(locked);

        log.debug(
                "Rotated refresh token in family {} for user {}",
                locked.getFamilyId(),
                locked.getUserId());

        return newResult.entity();
    }

    /**
     * Validates a raw refresh token: hashes it, looks up the token hash, checks expiry and
     * revocation status. Updates {@code lastUsedAt} on success.
     *
     * @param rawToken the raw token string from the client
     * @return the refresh token entity if valid
     * @throws TokenException if token not found, expired, or revoked ({@code AUTH_007})
     */
    @Transactional
    public RefreshToken validateRefreshToken(String rawToken) {
        String tokenHash = hashingService.hashToken(rawToken);

        RefreshToken token =
                refreshTokenRepository
                        .findValidToken(tokenHash, Instant.now())
                        .orElseThrow(() -> new TokenException(AuthFaultCode.AUTH_007));

        try {
            token.setLastUsedAt(Instant.now());
            refreshTokenRepository.save(token);
        } catch (Exception e) {
            log.warn(
                    "Could not update lastUsedAt for refresh token {}: {}",
                    token.getId(),
                    e.getMessage());
        }

        return token;
    }

    /**
     * Revokes a single refresh token with a reason.
     *
     * @param token the token to revoke
     * @param reason the revocation reason (e.g., "LOGOUT", "ADMIN_REVOKE")
     */
    @Transactional
    public void revokeToken(RefreshToken token, String reason) {
        token.setRevoked(true);
        token.setRevokedAt(Instant.now());
        token.setRevokedReason(reason);
        refreshTokenRepository.save(token);
        log.debug("Revoked refresh token {} (reason: {})", token.getId(), reason);
    }

    /**
     * Revokes all active refresh tokens for a user. Used on password change, account deletion, or
     * security events.
     *
     * @param userId the user ID
     * @param reason the revocation reason
     */
    @Transactional
    public void revokeAllUserTokens(UUID userId, String reason) {
        int count = refreshTokenRepository.revokeAllUserTokens(userId, Instant.now(), reason);
        log.info("Revoked {} refresh token(s) for user {} (reason: {})", count, userId, reason);
    }

    /**
     * Revokes all tokens in a family. Used when token theft is detected.
     *
     * @param familyId the token family ID
     * @param reason the revocation reason
     */
    @Transactional
    public void revokeTokenFamily(UUID familyId, String reason) {
        int count = refreshTokenRepository.revokeFamilyTokens(familyId, Instant.now(), reason);
        log.debug("Revoked {} token(s) in family {} (reason: {})", count, familyId, reason);
    }

    /**
     * Checks if a user has reached the maximum concurrent sessions limit.
     *
     * @param userId the user ID
     * @return {@code true} if at or above the limit
     */
    public boolean hasExceededSessionLimit(UUID userId) {
        long active = refreshTokenRepository.countActiveTokensByUser(userId, Instant.now());

        return active >= authProperties.getSession().getMaxConcurrentSessions();
    }

    /**
     * Returns the count of active refresh tokens for a user.
     *
     * @param userId the user ID
     * @return active token count
     */
    public int getActiveTokenCount(UUID userId) {
        return (int) refreshTokenRepository.countActiveTokensByUser(userId, Instant.now());
    }

    /**
     * Creates a new refresh token within an existing family (used during rotation).
     *
     * @param userId the user ID
     * @param familyId the existing family ID
     * @param originalIpHash the IP hash from the first token in the family
     * @param currentIpHash the current request IP hash
     * @param userAgentHash the current request user agent hash
     * @param deviceFingerprint the device fingerprint
     * @return the new token entity and raw token
     */
    private RefreshTokenCreationResult createRefreshTokenInFamily(
            UUID userId,
            UUID familyId,
            String originalIpHash,
            String currentIpHash,
            String userAgentHash,
            String deviceFingerprint) {

        String rawToken = hashingService.generateSecureToken();

        String tokenHash = hashingService.hashToken(rawToken);
        Instant expiresAt =
                Instant.now().plusSeconds(authProperties.getJwt().getRefreshTokenExpirySeconds());

        RefreshToken entity =
                RefreshToken.builder()
                        .tokenHash(tokenHash)
                        .userId(userId)
                        .familyId(familyId)
                        .ipHash(currentIpHash)
                        .userAgentHash(userAgentHash)
                        .deviceFingerprint(deviceFingerprint)
                        .expiresAt(expiresAt)
                        .createdFromIpHash(originalIpHash)
                        .build();

        entity = refreshTokenRepository.save(entity);
        return new RefreshTokenCreationResult(entity, rawToken);
    }

    /**
     * Result of refresh token creation containing the persisted entity and the raw token (only
     * returned once to the client).
     *
     * @param entity the persisted refresh token
     * @param rawToken the raw token string for client delivery
     */
    public record RefreshTokenCreationResult(RefreshToken entity, String rawToken) {}
}
