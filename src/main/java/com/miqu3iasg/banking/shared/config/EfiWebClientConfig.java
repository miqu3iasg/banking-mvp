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
 * <p>Builds {@link WebClient} beans with client certificate (PKCS#12) and server certificate
 * validation (trust manager), per ADR-011.
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties({EfiPixProperties.class, EfiBoletoProperties.class})
public class EfiWebClientConfig {

    /** The Truststore Path Property. */
    public static final String TRUSTSTORE_PATH_PROPERTY = "EFI_TRUSTSTORE_PATH";

    /** The Truststore Password Property. */
    public static final String TRUSTSTORE_PASSWORD_PROPERTY = "EFI_TRUSTSTORE_PASSWORD";

    /** The Web Client Builder Provider. */
    private final ObjectProvider<Builder> webClientBuilderProvider;

    /**
     * Constructs an EfiWebClientConfig.
     *
     * @param webClientBuilderProviderValue the webClientBuilderProviderValue.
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
     * @param props the Efí Pix properties
     * @return a configured WebClient
     * @throws Exception if certificate loading fails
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
     * @param props the Efí Boleto properties
     * @return a configured WebClient
     * @throws Exception if certificate loading fails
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

    private TrustManagerFactory buildTrustManagerFactory() throws IOException {
        String trustStorePath = System.getProperty(TRUSTSTORE_PATH_PROPERTY);
        if (trustStorePath == null || trustStorePath.isBlank()) {
            throw new IllegalStateException(
                    TRUSTSTORE_PATH_PROPERTY
                            + " must be set to validate the Efí Bank server certificate (mTLS)");
        }

        String trustStorePassword = System.getProperty(TRUSTSTORE_PASSWORD_PROPERTY);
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

    private static boolean isEffectivelyEmpty(String value) {
        final String unresolvedSpringPlaceholder = "${";
        return value == null || value.isBlank() || value.startsWith(unresolvedSpringPlaceholder);
    }
}
