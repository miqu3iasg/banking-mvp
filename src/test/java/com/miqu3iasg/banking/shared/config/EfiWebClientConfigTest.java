package com.miqu3iasg.banking.shared.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.miqu3iasg.banking.pix.config.EfiPixProperties;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Tests for {@link EfiWebClientConfig}.
 *
 * <h2>Test Conditions</h2>
 *
 * <ul>
 *   <li><b>No external dependencies:</b> All external services are mocked using Mockito.
 *   <li><b>No network required:</b> Tests do not connect to Efí Bank or any external server.
 *   <li><b>Isolation:</b> Each test method mocks all dependencies independently and can run in any
 *       order.
 *   <li><b>Test resources:</b> Uses {@code src/test/resources/test-cert.p12} as a PKCS#12 keystore
 *       with password {@code changeit}.
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EfiWebClientConfigTest {

    /** The Truststore Path Property. */
    private static final String TRUSTSTORE_PATH_PROPERTY = "EFI_TRUSTSTORE_PATH";

    /** The Truststore Password Property. */
    private static final String TRUSTSTORE_PASSWORD_PROPERTY = "EFI_TRUSTSTORE_PASSWORD";

    /** The Test Cert Path. */
    private static final String TEST_CERT_PATH = "classpath:test-cert.p12";

    /** The Test Cert Password. */
    private static final String TEST_CERT_PASSWORD = "changeit";

    /** The Pix Props. */
    @Mock private EfiPixProperties pixProps;

    /** The webClientBuilderProvider. */
    @Mock private ObjectProvider<WebClient.Builder> webClientBuilderProvider;

    /** The webClientBuilder. */
    @Mock private WebClient.Builder webClientBuilder;

    /** The webClient. */
    @Mock private WebClient webClient;

    @Test
    void buildMtlsHttpClientWithTrustStorePathSetsTrustManager() throws Exception {
        // Given: A truststore path that points to an existing PKCS#12 file
        System.setProperty(TRUSTSTORE_PATH_PROPERTY, "src/test/resources/test-cert.p12");
        System.setProperty(TRUSTSTORE_PASSWORD_PROPERTY, TEST_CERT_PASSWORD);

        EfiProperties props = mock(EfiProperties.class);
        when(props.certificatePath()).thenReturn(TEST_CERT_PATH);
        when(props.certificatePassword()).thenReturn(TEST_CERT_PASSWORD);
        when(props.responseTimeoutInSeconds()).thenReturn(30);
        when(props.baseUrl()).thenReturn("https://pix-h.api.efipay.com.br");

        when(webClientBuilderProvider.getIfAvailable(any())).thenReturn(webClientBuilder);
        when(webClientBuilder.clone()).thenReturn(webClientBuilder);
        when(webClientBuilder.baseUrl(anyString())).thenReturn(webClientBuilder);
        when(webClientBuilder.clientConnector(any())).thenReturn(webClientBuilder);
        when(webClientBuilder.defaultHeader(anyString(), anyString())).thenReturn(webClientBuilder);
        when(webClientBuilder.build()).thenReturn(webClient);

        EfiWebClientConfig config = new EfiWebClientConfig(webClientBuilderProvider);

        try {
            // When: buildMtlsHttpClient is called with a valid truststore path
            WebClient result = config.buildMtlsHttpClient(props);

            // Then: It should succeed (trustManager was configured from the truststore)
            assertThat(result).isSameAs(webClient);
        } finally {
            System.clearProperty(TRUSTSTORE_PATH_PROPERTY);
            System.clearProperty(TRUSTSTORE_PASSWORD_PROPERTY);
        }
    }

    @Test
    void buildMtlsHttpClientWithNonExistentTrustStoreThrowsIOException() throws Exception {
        // Given: A non-existent truststore path
        Path tempDir = Files.createTempDirectory("efi-truststore-test");

        Path nonExistentTruststore = tempDir.resolve("nonexistent.p12");

        EfiProperties props = mock(EfiProperties.class);
        when(props.certificatePath()).thenReturn(TEST_CERT_PATH);
        when(props.certificatePassword()).thenReturn(TEST_CERT_PASSWORD);
        when(props.responseTimeoutInSeconds()).thenReturn(30);
        when(props.baseUrl()).thenReturn("https://pix-h.api.efipay.com.br");

        System.setProperty(TRUSTSTORE_PATH_PROPERTY, nonExistentTruststore.toString());
        System.setProperty(TRUSTSTORE_PASSWORD_PROPERTY, TEST_CERT_PASSWORD);

        try {
            EfiWebClientConfig config = new EfiWebClientConfig(webClientBuilderProvider);
            when(webClientBuilderProvider.getIfAvailable(any())).thenReturn(webClientBuilder);
            when(webClientBuilder.clone()).thenReturn(webClientBuilder);
            when(webClientBuilder.baseUrl(anyString())).thenReturn(webClientBuilder);
            when(webClientBuilder.clientConnector(any())).thenReturn(webClientBuilder);
            when(webClientBuilder.defaultHeader(anyString(), anyString()))
                    .thenReturn(webClientBuilder);
            when(webClientBuilder.build()).thenReturn(webClient);

            // When: buildMtlsHttpClient is called with a non-existent truststore
            // Then: It should throw an IOException because the truststore file doesn't exist
            assertThatThrownBy(() -> config.buildMtlsHttpClient(props))
                    .isInstanceOf(java.io.IOException.class);
        } finally {
            System.clearProperty(TRUSTSTORE_PATH_PROPERTY);
            System.clearProperty(TRUSTSTORE_PASSWORD_PROPERTY);
            Files.deleteIfExists(nonExistentTruststore);
            Files.deleteIfExists(tempDir);
        }
    }

    @Test
    void buildMtlsHttpClientWithoutTrustStorePathThrowsIllegalStateException() throws Exception {
        // Given: No EFI_TRUSTSTORE_PATH set (server-cert validation is mandatory)
        System.clearProperty(TRUSTSTORE_PATH_PROPERTY);
        System.clearProperty(TRUSTSTORE_PASSWORD_PROPERTY);
        clearEnvironmentVariable(TRUSTSTORE_PATH_PROPERTY);
        clearEnvironmentVariable(TRUSTSTORE_PASSWORD_PROPERTY);

        EfiProperties props = mock(EfiProperties.class);
        when(props.certificatePath()).thenReturn(TEST_CERT_PATH);
        when(props.certificatePassword()).thenReturn(TEST_CERT_PASSWORD);
        when(props.responseTimeoutInSeconds()).thenReturn(30);
        when(props.baseUrl()).thenReturn("https://pix-h.api.efipay.com.br");

        EfiWebClientConfig config = new EfiWebClientConfig(webClientBuilderProvider);

        // When: buildMtlsHttpClient is called without trustStorePath
        // Then: It should throw IllegalStateException (no silent JDK truststore fallback)
        assertThatThrownBy(() -> config.buildMtlsHttpClient(props))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(TRUSTSTORE_PATH_PROPERTY);
    }

    @Test
    void buildMtlsHttpClientWithoutTrustStorePasswordThrowsIllegalStateException()
            throws Exception {
        // Given: Truststore path set but no password
        System.setProperty(TRUSTSTORE_PATH_PROPERTY, "src/test/resources/test-cert.p12");
        System.clearProperty(TRUSTSTORE_PASSWORD_PROPERTY);
        clearEnvironmentVariable(TRUSTSTORE_PASSWORD_PROPERTY);

        EfiProperties props = mock(EfiProperties.class);
        when(props.certificatePath()).thenReturn(TEST_CERT_PATH);
        when(props.certificatePassword()).thenReturn(TEST_CERT_PASSWORD);
        when(props.responseTimeoutInSeconds()).thenReturn(30);
        when(props.baseUrl()).thenReturn("https://pix-h.api.efipay.com.br");

        EfiWebClientConfig config = new EfiWebClientConfig(webClientBuilderProvider);

        try {
            // When: buildMtlsHttpClient is called without truststore password
            // Then: It should throw IllegalStateException
            assertThatThrownBy(() -> config.buildMtlsHttpClient(props))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(TRUSTSTORE_PASSWORD_PROPERTY);
        } finally {
            System.clearProperty(TRUSTSTORE_PATH_PROPERTY);
            System.clearProperty(TRUSTSTORE_PASSWORD_PROPERTY);
        }
    }

    /**
     * Clears an environment variable using reflection, since {@link System#clearEnv} does not
     * exist. Each Surefire forked JVM gets a fresh copy of the environment, so clearing here does
     * not affect other test classes.
     */
    private static void clearEnvironmentVariable(String name) {
        try {
            java.lang.reflect.Field field =
                    Class.forName("java.lang.ProcessEnvironment")
                            .getDeclaredField("theEnvironment");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.Map<String, String> env = (java.util.Map<String, String>) field.get(null);
            env.remove(name);
        } catch (Exception e) {
            // Environment variable clearing not supported on this platform
        }
    }
}
