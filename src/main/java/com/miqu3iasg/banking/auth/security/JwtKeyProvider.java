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

/** Class JwtKeyProvider. */
@Component
public class JwtKeyProvider {

    /** The Log. */
    private static final Logger LOG = LoggerFactory.getLogger(JwtKeyProvider.class);

    /** The Key Algorithm. */
    private static final String KEY_ALGORITHM = "RSA";

    /** The Signature Algorithm. */
    private static final String SIGNATURE_ALGORITHM = "SHA256withRSA";

    /** The Public Key Path. */
    @Value("${auth.jwt.public-key-path:}")
    private String publicKeyPath;

    /** The Private Key Path. */
    @Value("${auth.jwt.private-key-path:}")
    private String privateKeyPath;

    /** The Key Size. */
    @Value("${auth.jwt.key-size:4096}")
    private int keySize;

    /** The Key Rotation Timestamp. */
    @Getter private PrivateKey privateKey;

    /** The publicKey. */
    @Getter private PublicKey publicKey;

    /** The currentKeyPair. */
    @Getter private KeyPair currentKeyPair;

    /** The previousKeyPair. */
    @Getter private KeyPair previousKeyPair;

    /** The keyRotationTimestamp. */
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

    private boolean isProductionProfile() {
        String activeProfiles = System.getenv("SPRING_PROFILES_ACTIVE");
        return activeProfiles != null
                && (activeProfiles.contains("prod") || activeProfiles.contains("production"));
    }

    private void loadKeysFromFiles()
            throws IOException, NoSuchAlgorithmException, InvalidKeySpecException {
        loadKeysFromFiles(publicKeyPath, privateKeyPath);
    }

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

    public boolean isKeyFromRotation(long tokenIssuedAt) {
        if (previousKeyPair == null || keyRotationTimestamp == 0) {
            return false;
        }
        return tokenIssuedAt < keyRotationTimestamp;
    }

    public PublicKey getKeyForToken(long issuedAt) {
        if (isKeyFromRotation(issuedAt) && previousKeyPair != null) {
            return previousKeyPair.getPublic();
        }
        return currentKeyPair.getPublic();
    }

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
