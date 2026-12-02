package com.miqu3iasg.banking.auth.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import com.miqu3iasg.banking.auth.config.RedisConfig.TokenBlacklistService;
import com.miqu3iasg.banking.auth.domain.AccountStatus;
import com.miqu3iasg.banking.auth.security.JwtKeyProvider;
import com.miqu3iasg.banking.auth.security.JwtService;
import io.jsonwebtoken.Claims;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Class JwtServiceTest. */
@ExtendWith(MockitoExtension.class)
class JwtServiceTest {
    /** The Key Provider. */
    @Mock private JwtKeyProvider keyProvider;

    /** The authProperties. */
    @Mock private AuthProperties authProperties;

    /** The tokenBlacklistService. */
    @Mock private TokenBlacklistService tokenBlacklistService;

    /** The jwtService. */
    @InjectMocks private JwtService jwtService;

    /** The userId. */
    private final UUID userId = UUID.randomUUID();

    /** The Email. */
    private final String email = "user@example.com";

    /** The Roles. */
    private final Set<String> roles = Set.of("USER");

    /** The Active. */
    private final AccountStatus status = AccountStatus.ACTIVE;

    @BeforeEach
    void setUp() throws Exception {
        // Mock AuthProperties JWT settings
        AuthProperties.Jwt jwt = mock(AuthProperties.Jwt.class);
        when(authProperties.getJwt()).thenReturn(jwt);
        when(jwt.getAudience()).thenReturn("test-audience");
        when(jwt.getIssuer()).thenReturn("test-issuer");
        when(jwt.getAccessTokenExpirySeconds()).thenReturn(3600);

        // Generate a real RSA key pair for signing and verification
        java.security.KeyPairGenerator keyGen = java.security.KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        java.security.KeyPair keyPair = keyGen.generateKeyPair();
        PrivateKey privateKey = keyPair.getPrivate();

        PublicKey publicKey = keyPair.getPublic();
        when(keyProvider.getKeyId()).thenReturn("test-key-id");
        when(keyProvider.getPrivateKey()).thenReturn(privateKey);
        when(keyProvider.getPublicKey()).thenReturn(publicKey);
        when(keyProvider.getPreviousKeyPair()).thenReturn(null);
        // Also mock getKeyId method that may be used elsewhere
        when(keyProvider.getKeyId()).thenReturn("test-key-id");
        // Ensure the parser is initialized after mocking
        jwtService.init();
    }

    @Test
    void generateAndParseTokenSuccess() {
        String token =
                jwtService.generateAccessToken(
                        userId, email, roles, Collections.emptyMap(), status);
        assertNotNull(token, "Generated token should not be null");

        Claims claims = jwtService.parseToken(token);
        assertEquals(userId.toString(), claims.getSubject());
        assertEquals(email, claims.get("email", String.class));
        assertEquals(status.name(), claims.get("status", String.class));
    }

    @Test
    void validateTokenNotBlacklistedTrue() {
        String token =
                jwtService.generateAccessToken(
                        userId, email, roles, Collections.emptyMap(), status);
        when(tokenBlacklistService.isBlacklisted(anyString())).thenReturn(false);
        assertTrue(jwtService.validateToken(token));
    }

    @Test
    void validateTokenBlacklistedFalse() {
        String token =
                jwtService.generateAccessToken(
                        userId, email, roles, Collections.emptyMap(), status);
        when(tokenBlacklistService.isBlacklisted(anyString())).thenReturn(true);
        assertFalse(jwtService.validateToken(token));
    }
}
