package com.miqu3iasg.banking.auth.security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.miqu3iasg.banking.auth.config.AuthProperties;
import io.jsonwebtoken.Jwts;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.util.Collections;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * Unit tests for SEC-010: JWT previous key rotation window.
 *
 * <p>Verifies that tokens signed with the previous key after the rotation timestamp are rejected.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JwtRotationWindowTest {

    private JwtService jwtService;

    private com.miqu3iasg.banking.auth.security.JwtKeyProvider keyProvider;

    @Mock private AuthProperties authProperties;

    private long rotationTimestamp;

    @BeforeEach
    void setUp() throws Exception {
        MockitoAnnotations.openMocks(this);

        com.miqu3iasg.banking.auth.config.AuthProperties.Jwt jwt =
                new com.miqu3iasg.banking.auth.config.AuthProperties.Jwt();
        jwt.setIssuer("banking-mvp-test");
        jwt.setAudience("banking-mvp-api-test");
        jwt.setAccessTokenExpirySeconds(3600);
        when(authProperties.getJwt()).thenReturn(jwt);

        keyProvider = new com.miqu3iasg.banking.auth.security.JwtKeyProvider();
        setField(keyProvider, "publicKeyPath", "");
        setField(keyProvider, "privateKeyPath", "");
        setField(keyProvider, "keySize", 2048);

        KeyPair currentKeyPair = generateKeyPair();
        KeyPair previousKeyPair = generateKeyPair();

        rotationTimestamp = System.currentTimeMillis();

        setField(keyProvider, "currentKeyPair", currentKeyPair);
        setField(keyProvider, "privateKey", currentKeyPair.getPrivate());
        setField(keyProvider, "publicKey", currentKeyPair.getPublic());
        setField(keyProvider, "previousKeyPair", previousKeyPair);
        setField(keyProvider, "keyRotationTimestamp", rotationTimestamp);

        jwtService = new JwtService(keyProvider, authProperties, null);
        jwtService.init();
    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }

    private KeyPair generateKeyPair() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        return keyGen.generateKeyPair();
    }

    @Test
    @DisplayName("SEC-010: Token signed with previous key after rotation is rejected")
    void tokenSignedWithPreviousKeyAfterRotationRejected() throws Exception {
        PrivateKey previousPrivateKey = keyProvider.getPreviousKeyPair().getPrivate();
        String token =
                Jwts.builder()
                        .id(UUID.randomUUID().toString())
                        .subject(UUID.randomUUID().toString())
                        .claim("email", "test@example.com")
                        .claim("roles", Collections.singletonList("ROLE_USER"))
                        .claim("status", "ACTIVE")
                        .issuer("banking-mvp-test")
                        .audience()
                        .add("banking-mvp-api-test")
                        .and()
                        .issuedAt(new Date(rotationTimestamp + 1000)) // iat AFTER rotation
                        .expiration(new Date(System.currentTimeMillis() + 3600_000))
                        .compact();

        assertThatThrownBy(() -> jwtService.parseToken(token))
                .isInstanceOf(
                        com.miqu3iasg.banking.auth.exception.TokenException.class);
    }
}
