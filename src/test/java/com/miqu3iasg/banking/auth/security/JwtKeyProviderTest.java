package com.miqu3iasg.banking.auth.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link JwtKeyProvider}.
 *
 * <h2>Test Conditions</h2>
 *
 * <ul>
 *   <li><b>File system access:</b> These tests create, read, and delete files under {@code
 *       data/keys/}. They must run with file system write permissions and POSIX-compliant
 *       permission support.
 *   <li><b>Isolation:</b> These tests create and delete files in {@code data/keys/}. They should
 *       not run concurrently with other tests that touch the same directory.
 *   <li><b>No Redis required:</b> These tests do not require Redis or any external services.
 * </ul>
 */
class JwtKeyProviderTest {

    /** The Key Dir. */
    private static final Path KEY_DIR = Path.of("data/keys");

    /** The Priv Key Path. */
    private static final Path PRIV_KEY_PATH = KEY_DIR.resolve("jwt-private.der");

    /** The Pub Key Path. */
    private static final Path PUB_KEY_PATH = KEY_DIR.resolve("jwt-public.der");

    @BeforeEach
    void removeStaleKeys() throws Exception {
        cleanup();
    }

    @AfterEach
    void cleanup() throws Exception {
        Files.deleteIfExists(PRIV_KEY_PATH);
        Files.deleteIfExists(PUB_KEY_PATH);
        Files.deleteIfExists(KEY_DIR);
    }

    @Test
    void generateKeysCreatesPrivateKeyWithOwnerOnlyPermissions() throws Exception {
        JwtKeyProvider provider = new JwtKeyProvider();

        java.lang.reflect.Field publicKeyPathField =
                JwtKeyProvider.class.getDeclaredField("publicKeyPath");
        publicKeyPathField.setAccessible(true);

        publicKeyPathField.set(provider, PUB_KEY_PATH.toString());

        java.lang.reflect.Field privateKeyPathField =
                JwtKeyProvider.class.getDeclaredField("privateKeyPath");
        privateKeyPathField.setAccessible(true);

        privateKeyPathField.set(provider, PRIV_KEY_PATH.toString());

        java.lang.reflect.Field keySizeField = JwtKeyProvider.class.getDeclaredField("keySize");
        keySizeField.setAccessible(true);
        keySizeField.set(provider, 2048);

        provider.generateKeys();

        Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(PRIV_KEY_PATH);

        assertThat(permissions)
                .containsExactlyInAnyOrder(
                        PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
    }

    @Test
    void initCorrectsExistingPrivateKeyPermissionsToOwnerOnly() throws Exception {
        JwtKeyProvider provider = new JwtKeyProvider();

        // Generate a real RSA key pair
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048, new SecureRandom());
        KeyPair keyPair = keyGen.generateKeyPair();

        // Write private key with 644 permissions (group/other read)
        Files.createDirectories(KEY_DIR);
        Files.write(PRIV_KEY_PATH, keyPair.getPrivate().getEncoded());
        Files.setPosixFilePermissions(
                PRIV_KEY_PATH,
                Set.of(
                        PosixFilePermission.OWNER_READ,
                        PosixFilePermission.OWNER_WRITE,
                        PosixFilePermission.GROUP_READ,
                        PosixFilePermission.OTHERS_READ));

        // Write public key with 644 permissions
        Files.write(PUB_KEY_PATH, keyPair.getPublic().getEncoded());
        Files.setPosixFilePermissions(
                PUB_KEY_PATH,
                Set.of(
                        PosixFilePermission.OWNER_READ,
                        PosixFilePermission.GROUP_READ,
                        PosixFilePermission.OTHERS_READ));

        java.lang.reflect.Field publicKeyPathField =
                JwtKeyProvider.class.getDeclaredField("publicKeyPath");
        publicKeyPathField.setAccessible(true);

        publicKeyPathField.set(provider, PUB_KEY_PATH.toString());

        java.lang.reflect.Field privateKeyPathField =
                JwtKeyProvider.class.getDeclaredField("privateKeyPath");
        privateKeyPathField.setAccessible(true);

        privateKeyPathField.set(provider, PRIV_KEY_PATH.toString());

        provider.init();

        Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(PRIV_KEY_PATH);

        assertThat(permissions)
                .containsExactlyInAnyOrder(
                        PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
    }
}
