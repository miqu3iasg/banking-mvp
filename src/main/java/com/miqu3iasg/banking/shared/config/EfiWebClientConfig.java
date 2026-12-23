package com.miqu3iasg.banking.shared.config;

import com.miqu3iasg.banking.boleto.config.EfiBoletoProperties;
import com.miqu3iasg.banking.pix.config.EfiPixProperties;
import io.netty.handler.ssl.SslContextBuilder;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.time.Duration;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.TrustManagerFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClient.Builder;
import reactor.netty.http.client.HttpClient;

/**
 * Configures mTLS-enabled WebClient instances for Efí Bank integration.
 *
 * <p>Builds one {@link WebClient} per integration with a client certificate (PKCS#12) and server
 * certificate validation (trust manager), per ADR-011. Both are mandatory: the client certificate
 * authenticates the application, the trust store validates Efí's certificate chain.
 *
 * <p>The trust store is not Spring configuration. It is read from the JVM system properties {@value
 * #TRUSTSTORE_PATH_PROPERTY} and {@value #TRUSTSTORE_PASSWORD_PROPERTY}, and startup fails if
 * either is missing. The client certificate comes from {@code efi.pix.*}/{@code efi.boleto.*}.
 *
 * <p>Beans are created unless {@code efi.webclient.enabled=false}.
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties({EfiPixProperties.class, EfiBoletoProperties.class})
public class EfiWebClientConfig {

    /**
     * System property holding the PKCS#12 trust store used to validate Efí's server certificate.
     */
    public static final String TRUSTSTORE_PATH_PROPERTY = "EFI_TRUSTSTORE_PATH";

    /**
     * System property holding the password of the trust store named by {@link
     * #TRUSTSTORE_PATH_PROPERTY}.
     */
    public static final String TRUSTSTORE_PASSWORD_PROPERTY = "EFI_TRUSTSTORE_PASSWORD";

    /**
     * Optional Boot-provided builder. Reusing it keeps Boot's customizers (for example metrics and
     * codecs) on the resulting clients.
     */
    private final ObjectProvider<Builder> webClientBuilderProvider;

    /**
     * Constructs an EfiWebClientConfig.
     *
     * @param webClientBuilderProviderValue provider of the builder to clone for each client
     */
    public EfiWebClientConfig(ObjectProvider<Builder> webClientBuilderProviderValue) {
        this.webClientBuilderProvider = webClientBuilderProviderValue;
    }

    /**
     * Creates a default WebClient builder bean if none exists.
     *
     * @return a new WebClient builder
     */
    @Bean
    @ConditionalOnMissingBean
    public Builder webClientBuilder() {
        return WebClient.builder();
    }

    /**
     * Creates the Efí Pix WebClient bean.
     *
     * <p>The logged base URL is derived only from the sandbox flag; the client itself uses {@code
     * props.baseUrl()}, which may be overridden for tests, so the two can differ.
     *
     * @param props the Efí Pix properties
     * @return a configured WebClient
     * @throws Exception if certificate or trust store loading fails
     */
    @Bean
    public WebClient efiPixWebClient(EfiPixProperties props) throws Exception {
        log.info(
                "Configuring Efí Pix WebClient with base URL: {}",
                props.sandbox()
                        ? "https://pix-h.api.efipay.com.br"
                        : "https://pix.api.efipay.com.br");

        return buildMtlsHttpClient(props);
    }

    /**
     * Creates the Efí Boleto WebClient bean.
     *
     * <p>The logged base URL is derived only from the sandbox flag; the client itself uses {@code
     * props.baseUrl()}, which may be overridden for tests, so the two can differ.
     *
     * @param props the Efí Boleto properties
     * @return a configured WebClient
     * @throws Exception if certificate or trust store loading fails
     */
    @Bean
    public WebClient efiBoletoWebClient(EfiBoletoProperties props) throws Exception {
        log.info(
                "Configuring Efí Boleto WebClient with base URL: {}",
                props.sandbox()
                        ? "https://boleto-h.api.efipay.com.br"
                        : "https://boleto.api.efipay.com.br");

        return buildMtlsHttpClient(props);
    }

    /**
     * Builds an mTLS-enabled WebClient for the given Efí properties.
     *
     * <p>Package-private so tests can build a client without the Spring context. Sets the JSON
     * content type, the base URL from the properties, and the response timeout; no connect timeout
     * is configured.
     *
     * @param props the Efí properties, never {@code null}
     * @return a configured WebClient
     * @throws Exception if certificate or trust store loading fails
     */
    WebClient buildMtlsHttpClient(EfiProperties props) throws Exception {
        var keyManagerFactory = buildKeyManagerFactory(props);

        var nettySslContextBuilder = SslContextBuilder.forClient().keyManager(keyManagerFactory);

        var trustManagerFactory = buildTrustManagerFactory();
        nettySslContextBuilder.trustManager(trustManagerFactory);

        var nettySslContext = nettySslContextBuilder.build();

        var httpClient =
                HttpClient.create()
                        .secure(sslSpec -> sslSpec.sslContext(nettySslContext))
                        .responseTimeout(Duration.ofSeconds(props.responseTimeoutInSeconds()));

        return webClientBuilderProvider
                .getIfAvailable(WebClient::builder)
                .clone()
                .baseUrl(props.baseUrl())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /**
     * Loads the client PKCS#12 certificate into a key manager factory.
     *
     * <p>An empty, blank, or unresolved Spring placeholder password is treated as "no password":
     * the store is opened with a {@code null} MAC password and the key entry with an empty
     * password. Any load failure is wrapped in a {@link RuntimeException} that names the path.
     *
     * @param props the Efí properties carrying the certificate path and password
     * @return a key manager factory for the client certificate
     * @throws Exception if the certificate cannot be opened or initialised
     */
    private KeyManagerFactory buildKeyManagerFactory(EfiProperties props) throws Exception {
        var keyStore = KeyStore.getInstance("PKCS12");

        char[] keyEntryPassword =
                isEffectivelyEmpty(props.certificatePassword())
                        ? new char[0]
                        : props.certificatePassword().toCharArray();

        char[] macPassword = keyEntryPassword.length > 0 ? keyEntryPassword : null;

        try (InputStream inputStream = openCertificate(props.certificatePath())) {
            keyStore.load(inputStream, macPassword);
        } catch (Exception exception) {
            throw new RuntimeException(
                    "Failed to load PKCS#12 certificate from path: %s"
                            .formatted(props.certificatePath()),
                    exception);
        }

        var keyManagerFactory =
                KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());

        keyManagerFactory.init(keyStore, keyEntryPassword);

        log.debug(
                "Successfully loaded PKCS#12 certificate for Efí WebClient from path: {}",
                props.certificatePath());

        return keyManagerFactory;
    }

    /**
     * Loads the server trust store from the JVM system properties.
     *
     * <p>Both properties are mandatory and blank values are rejected, so a misconfigured deployment
     * fails at startup instead of silently trusting every server certificate.
     *
     * @return a trust manager factory for the configured store
     * @throws IOException if the store cannot be read or initialised
     * @throws IllegalStateException if either system property is missing or blank
     */
    private TrustManagerFactory buildTrustManagerFactory() throws IOException {
        String trustStorePath = System.getProperty(TRUSTSTORE_PATH_PROPERTY);
        if (trustStorePath == null || trustStorePath.isBlank()) {
            trustStorePath = System.getenv(TRUSTSTORE_PATH_PROPERTY);
        }
        if (trustStorePath == null || trustStorePath.isBlank()) {
            throw new IllegalStateException(
                    TRUSTSTORE_PATH_PROPERTY
                            + " must be set to validate the Efí Bank server certificate (mTLS)");
        }

        String trustStorePassword = System.getProperty(TRUSTSTORE_PASSWORD_PROPERTY);
        if (trustStorePassword == null || trustStorePassword.isBlank()) {
            trustStorePassword = System.getenv(TRUSTSTORE_PASSWORD_PROPERTY);
        }
        if (trustStorePassword == null || trustStorePassword.isBlank()) {
            throw new IllegalStateException(
                    TRUSTSTORE_PASSWORD_PROPERTY
                            + " must be set to validate the Efí Bank server certificate (mTLS)");
        }

        Path trustStorePathObj = Path.of(trustStorePath);

        try {
            KeyStore trustStore = KeyStore.getInstance("PKCS12");
            try (FileInputStream fis = new FileInputStream(trustStorePathObj.toFile())) {
                trustStore.load(fis, trustStorePassword.toCharArray());
            }

            TrustManagerFactory trustManagerFactory =
                    TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trustManagerFactory.init(trustStore);

            log.debug("Successfully loaded trust store from path: {}", trustStorePathObj);

            return trustManagerFactory;
        } catch (Exception e) {
            throw new IOException(
                    "Failed to load trust store from path: %s"
                            .formatted(trustStorePathObj.toAbsolutePath()),
                    e);
        }
    }

    /**
     * Opens the certificate as a stream, supporting {@code classpath:} and {@code file:} prefixes.
     *
     * <p>A plain path is resolved against the working directory and must exist; a missing file is
     * reported with both the absolute path and the raw value.
     *
     * @param rawPath the configured certificate location
     * @return an open stream; the caller closes it
     * @throws Exception if the path is blank or the file does not exist
     */
    private InputStream openCertificate(String rawPath) throws Exception {
        if (rawPath == null || rawPath.isBlank()) {
            throw new IllegalArgumentException("Certificate path must not be blank");
        }

        String path = rawPath.trim();

        if (path.startsWith("classpath:")) {
            String classpathLocation = path.substring("classpath:".length());

            Resource resource = new ClassPathResource(classpathLocation);

            return resource.getInputStream();
        }

        if (path.startsWith("file:")) {
            path = path.substring("file:".length());
        }

        Path filePath = Path.of(path);

        if (!Files.exists(filePath)) {
            throw new IllegalArgumentException(
                    "Certificate file not found at: %s (resolved from: %s)"
                            .formatted(filePath.toAbsolutePath(), rawPath));
        }

        return Files.newInputStream(filePath);
    }

    /**
     * Tells whether a password value should be treated as absent.
     *
     * <p>Besides {@code null} and blank, an unresolved {@code ${...}} placeholder counts as empty:
     * that is what Spring leaves behind when the referenced property is missing, and treating it as
     * a real password would fail the key store load.
     *
     * @param value the configured password
     * @return {@code true} if the value is null, blank, or an unresolved placeholder
     */
    private static boolean isEffectivelyEmpty(String value) {
        final String unresolvedSpringPlaceholder = "${";
        return value == null || value.isBlank() || value.startsWith(unresolvedSpringPlaceholder);
    }
}
