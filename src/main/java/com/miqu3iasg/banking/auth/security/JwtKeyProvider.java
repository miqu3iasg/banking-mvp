package com.miqu3iasg.banking.auth.security;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Set;
import lombok.Getter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Manages RSA key pairs for RS256 JWT signing and verification.
 *
 * <p>Supports two modes:
 *
 * <ul>
 *   <li><b>External keys (production):</b> Loads PEM/DER keys from filesystem paths configured via
 *       {@code auth.jwt.public-key-path} and {@code auth.jwt.private-key-path}. Keys should be
 *       sourced from Vault, AWS KMS, or equivalent. File permissions are restricted to owner-only.
 *   <li><b>Generated keys (dev/test):</b> Generates a new 4096-bit RSA key pair on startup,
 *       persists to {@code data/keys/}, and reuses on restart. Not suitable for production.
 * </ul>
 *
 * <p>Key rotation creates a new key pair, promotes the current to "previous", and updates the
 * timestamp. {@link JwtService} maintains parsers for both keys during the overlap window. The
 * {@code kid} header (SHA-256 of public key, truncated to 16 chars) identifies which key signed a
 * token.
 */
@Component
public class JwtKeyProvider {

    /** Logger for key operations. */
    private static final Logger LOG = LoggerFactory.getLogger(JwtKeyProvider.class);

    /** RSA key algorithm. */
    private static final String KEY_ALGORITHM = "RSA";

    /** Signature algorithm for RS256. */
    private static final String SIGNATURE_ALGORITHM = "SHA256withRSA";

    /** Path to public key file (PEM or DER). Required in production. */
    @Value("${auth.jwt.public-key-path:}")
    private String publicKeyPath;

    /** Path to private key file (PEM or DER). Required in production. */
    @Value("${auth.jwt.private-key-path:}")
    private String privateKeyPath;

    /** RSA key size in bits (default 4096). */
    @Value("${auth.jwt.key-size:4096}")
    private int keySize;

    /** Current private key for signing. */
    @Getter private PrivateKey privateKey;

    /** Current public key for verification. */
    @Getter private PublicKey publicKey;

    /** Current key pair (public + private). */
    @Getter private KeyPair currentKeyPair;

    /** Previous key pair, retained during rotation overlap for token validation. */
    @Getter private KeyPair previousKeyPair;

    /** Timestamp of last key rotation (millis since epoch). */
    private long keyRotationTimestamp;

    @PostConstruct
    public void init() {
        try {
            if (!publicKeyPath.isEmpty() && !privateKeyPath.isEmpty()) {
                loadKeysFromFiles();
                correctKeyFilePermissions();
            } else {
                if (isProductionProfile()) {
                    throw new IllegalStateException(
                            "JWT key paths must be configured in production. Use Vault or KMS.");
                }
                generateKeys();
            }
            LOG.info("JWT key provider initialized successfully");
        } catch (Exception e) {
            LOG.error("Failed to initialize JWT key provider", e);
            throw new IllegalStateException("Failed to initialize JWT key provider", e);
        }
    }

    /**
     * Detects if running in a production profile by checking SPRING_PROFILES_ACTIVE.
     *
     * @return {@code true} if profile contains "prod" or "production"
     */
    private boolean isProductionProfile() {
        String activeProfiles = System.getenv("SPRING_PROFILES_ACTIVE");
        return activeProfiles != null
                && (activeProfiles.contains("prod") || activeProfiles.contains("production"));
    }

    /**
     * Loads keys from configured file paths.
     *
     * @throws IOException if files cannot be read
     * @throws NoSuchAlgorithmException if RSA algorithm unavailable
     * @throws InvalidKeySpecException if key encoding is invalid
     */
    private void loadKeysFromFiles()
            throws IOException, NoSuchAlgorithmException, InvalidKeySpecException {
        loadKeysFromFiles(publicKeyPath, privateKeyPath);
    }

    /**
     * Loads RSA key pair from PEM/DER files.
     *
     * @param pubPath public key file path
     * @param privPath private key file path
     * @throws IOException if files cannot be read
     * @throws NoSuchAlgorithmException if RSA algorithm unavailable
     * @throws InvalidKeySpecException if key encoding is invalid
     */
    private void loadKeysFromFiles(String pubPath, String privPath)
            throws IOException, NoSuchAlgorithmException, InvalidKeySpecException {
        byte[] publicKeyBytes = Files.readAllBytes(Path.of(pubPath));
        byte[] privateKeyBytes = Files.readAllBytes(Path.of(privPath));

        X509EncodedKeySpec publicKeySpec = new X509EncodedKeySpec(publicKeyBytes);

        PKCS8EncodedKeySpec privateKeySpec = new PKCS8EncodedKeySpec(privateKeyBytes);

        KeyFactory keyFactory = KeyFactory.getInstance(KEY_ALGORITHM);
        this.publicKey = keyFactory.generatePublic(publicKeySpec);
        this.privateKey = keyFactory.generatePrivate(privateKeySpec);
        this.currentKeyPair = new KeyPair(publicKey, privateKey);
    }

    /**
     * Generates a new 4096-bit RSA key pair and persists to {@code data/keys/}. Reuses existing
     * keys if valid files are found.
     *
     * <p>Private key file permissions: owner read/write only. Public key: owner read only.
     *
     * @throws NoSuchAlgorithmException if RSA unavailable
     * @throws IOException if directory creation or file write fails
     */
    void generateKeys() throws NoSuchAlgorithmException, IOException {
        Path keyDir = Path.of("data/keys");

        Path pubKeyPath = keyDir.resolve("jwt-public.der");

        Path privKeyPath = keyDir.resolve("jwt-private.der");

        if (Files.exists(pubKeyPath) && Files.exists(privKeyPath)) {
            try {
                loadKeysFromFiles(pubKeyPath.toString(), privKeyPath.toString());
                LOG.info("Loaded persisted RSA key pair from data/keys");
                return;
            } catch (InvalidKeySpecException e) {
                LOG.warn(
                        "Persisted key files are corrupted, generating new keys: {}",
                        e.getMessage());
            }
        }

        KeyPairGenerator keyGen = KeyPairGenerator.getInstance(KEY_ALGORITHM);
        keyGen.initialize(keySize, new SecureRandom());
        this.currentKeyPair = keyGen.generateKeyPair();
        this.privateKey = currentKeyPair.getPrivate();
        this.publicKey = currentKeyPair.getPublic();

        Files.createDirectories(keyDir);
        // Restrict permissions: owner read/write only for private key, owner read for public key
        Files.write(pubKeyPath, publicKey.getEncoded());
        Files.setPosixFilePermissions(pubKeyPath, Set.of(PosixFilePermission.OWNER_READ));
        Files.write(privKeyPath, privateKey.getEncoded());
        Files.setPosixFilePermissions(
                privKeyPath,
                Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));

        LOG.warn(
                "Generated new RSA key pair and persisted to data/keys. "
                        + "For production, use Vault or KMS via auth.jwt.public-key-path / auth.jwt.private-key-path.");
    }

    /**
     * Applies restrictive file permissions to configured key files (owner read for public, owner
     * read/write for private). Best-effort; logs warnings on failure.
     */
    private void correctKeyFilePermissions() {
        if (publicKeyPath != null && !publicKeyPath.isEmpty()) {
            Path pubKeyPath = Path.of(publicKeyPath);
            if (Files.exists(pubKeyPath)) {
                try {
                    Files.setPosixFilePermissions(
                            pubKeyPath, Set.of(PosixFilePermission.OWNER_READ));
                } catch (IOException e) {
                    LOG.warn("Failed to set permissions on public key file: {}", pubKeyPath, e);
                }
            }
        }
        if (privateKeyPath != null && !privateKeyPath.isEmpty()) {
            Path privKeyPath = Path.of(privateKeyPath);
            if (Files.exists(privKeyPath)) {
                try {
                    Files.setPosixFilePermissions(
                            privKeyPath,
                            Set.of(
                                    PosixFilePermission.OWNER_READ,
                                    PosixFilePermission.OWNER_WRITE));
                } catch (IOException e) {
                    LOG.warn("Failed to set permissions on private key file: {}", privKeyPath, e);
                }
            }
        }
    }

    /**
     * Performs key rotation: promotes current key pair to "previous", generates a new current key
     * pair, and records the rotation timestamp. The previous key remains valid for token
     * verification until all tokens signed with it expire.
     */
    public void rotateKeys() {
        previousKeyPair = currentKeyPair;
        try {
            KeyPairGenerator keyGen = KeyPairGenerator.getInstance(KEY_ALGORITHM);
            keyGen.initialize(keySize, new SecureRandom());
            currentKeyPair = keyGen.generateKeyPair();
            privateKey = currentKeyPair.getPrivate();

            publicKey = currentKeyPair.getPublic();
            keyRotationTimestamp = System.currentTimeMillis();
            LOG.info("JWT keys rotated. Previous key will remain valid for overlap window.");
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("Failed to rotate keys", e);
        }
    }

    /**
     * Checks if a token (by issued-at timestamp) was signed with the previous (rotated) key.
     *
     * @param tokenIssuedAt the token's {@code iat} claim in milliseconds
     * @return {@code true} if token predates the last rotation and a previous key exists
     */
    public boolean isKeyFromRotation(long tokenIssuedAt) {
        if (previousKeyPair == null || keyRotationTimestamp == 0) {
            return false;
        }
        return tokenIssuedAt < keyRotationTimestamp;
    }

    /**
     * Returns the appropriate public key for verifying a token issued at the given time.
     *
     * @param issuedAt token issuance timestamp (millis)
     * @return the public key that signed the token
     */
    public PublicKey getKeyForToken(long issuedAt) {
        if (isKeyFromRotation(issuedAt) && previousKeyPair != null) {
            return previousKeyPair.getPublic();
        }
        return currentKeyPair.getPublic();
    }

    /**
     * Computes the Key ID ({@code kid}) as a URL-safe Base64-encoded SHA-256 hash of the current
     * public key, truncated to 16 characters. Included in JWT header for key identification.
     *
     * @return the key ID string
     */
    public String getKeyId() {
        try {
            return Base64.getUrlEncoder()
                    .encodeToString(
                            MessageDigest.getInstance("SHA-256").digest(publicKey.getEncoded()))
                    .substring(0, 16);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
