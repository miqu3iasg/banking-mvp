package com.miqu3iasg.banking.shared.config;

import com.miqu3iasg.banking.boleto.config.EfiBoletoProperties;
import com.miqu3iasg.banking.pix.config.EfiPixProperties;
import io.netty.handler.ssl.SslContextBuilder;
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

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.TrustManagerFactory;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyStore;
import java.time.Duration;

@Slf4j
@Configuration
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties({EfiPixProperties.class, EfiBoletoProperties.class})
public class EfiWebClientConfig
{

    public static final String TRUSTSTORE_PATH_PROPERTY = "EFI_TRUSTSTORE_PATH";
    public static final String TRUSTSTORE_PASSWORD_PROPERTY = "EFI_TRUSTSTORE_PASSWORD";

    private final ObjectProvider<Builder> webClientBuilderProvider;

    public EfiWebClientConfig(ObjectProvider<Builder> webClientBuilderProvider)
    {
        this.webClientBuilderProvider = webClientBuilderProvider;
    }

    @Bean
    @ConditionalOnMissingBean
    public Builder webClientBuilder()
    {
        return WebClient.builder();
    }

    @Bean
    public WebClient efiPixWebClient (EfiPixProperties props) throws Exception
    {
        log.info("Configuring Efí Pix WebClient with base URL: {}",
        props.sandbox() ? "https://pix-h.api.efipay.com.br" : "https://pix.api.efipay.com.br");

        return buildMtlsHttpClient(props);
    }

    @Bean
    public WebClient efiBoletoWebClient (EfiBoletoProperties props) throws Exception
    {
        log.info("Configuring Efí Boleto WebClient whe base URL: {}",
        props.sandbox() ? "https://boleto-h.api.efipay.com.br" : "https://boleto.api.efipay.com.br");

        return buildMtlsHttpClient(props);
    }

    WebClient buildMtlsHttpClient (EfiProperties props) throws Exception
    {
        var keyManagerFactory = buildKeyManagerFactory(props);

        var nettySslContextBuilder = SslContextBuilder.forClient()
            .keyManager(keyManagerFactory);

        var trustManagerFactory = buildTrustManagerFactory();
        nettySslContextBuilder.trustManager(trustManagerFactory);

        var nettySslContext = nettySslContextBuilder.build();

        var httpClient = HttpClient.create()
                                   .secure(sslSpec -> sslSpec.sslContext(nettySslContext))
                                   .responseTimeout(Duration.ofSeconds(props.responseTimeoutInSeconds()));

        return webClientBuilderProvider.getIfAvailable(WebClient::builder)
                                       .clone()
                                       .baseUrl(props.baseUrl())
                                       .clientConnector(new ReactorClientHttpConnector(httpClient))
                                       .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                                       .build();
    }

    private KeyManagerFactory buildKeyManagerFactory (EfiProperties props) throws Exception
    {
        var keyStore = KeyStore.getInstance("PKCS12");

        char[] keyEntryPassword = isEffectivelyEmpty(props.certificatePassword())
        ? new char[0]
        : props.certificatePassword().toCharArray();

        char[] macPassword = keyEntryPassword.length > 0 ? keyEntryPassword : null;

        try (InputStream inputStream = openCertificate(props.certificatePath()))
        {
            keyStore.load(inputStream, macPassword);
        }
        catch (Exception exception)
        {
            throw new RuntimeException(
                "Failed to load PKCS#12 certificate from path: %s".formatted(props.certificatePath()),
                exception
            );
        }

        var keyManagerFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());

        keyManagerFactory.init(keyStore, keyEntryPassword);

        log.debug("Successfully loaded PKCS#12 certificate for Efí WebClient from path: {}",
                  props.certificatePath());

        return keyManagerFactory;
    }

    private TrustManagerFactory buildTrustManagerFactory() throws IOException
    {
        String trustStorePath = System.getProperty(TRUSTSTORE_PATH_PROPERTY);
        if (trustStorePath == null || trustStorePath.isBlank())
        {
            throw new IllegalStateException(
                TRUSTSTORE_PATH_PROPERTY + " must be set to validate the Efí Bank server certificate (mTLS)");
        }

        String trustStorePassword = System.getProperty(TRUSTSTORE_PASSWORD_PROPERTY);
        if (trustStorePassword == null || trustStorePassword.isBlank())
        {
            throw new IllegalStateException(
                TRUSTSTORE_PASSWORD_PROPERTY + " must be set to validate the Efí Bank server certificate (mTLS)");
        }

        Path trustStorePathObj = Path.of(trustStorePath);

        try
        {
            KeyStore trustStore = KeyStore.getInstance("PKCS12");
            try (FileInputStream fis = new FileInputStream(trustStorePathObj.toFile()))
            {
                trustStore.load(fis, trustStorePassword.toCharArray());
            }

            TrustManagerFactory trustManagerFactory = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm());
            trustManagerFactory.init(trustStore);

            log.debug("Successfully loaded trust store from path: {}", trustStorePathObj);

            return trustManagerFactory;
        }
        catch (Exception e)
        {
            throw new IOException(
                "Failed to load trust store from path: %s".formatted(trustStorePathObj.toAbsolutePath()),
                e
            );
        }
    }

    private InputStream openCertificate (String rawPath) throws Exception
    {
        if (rawPath == null || rawPath.isBlank())
        {
            throw new IllegalArgumentException("Certificate path must not be blank");
        }

        String path = rawPath.trim();

        if (path.startsWith("classpath:"))
        {
            String classpathLocation = path.substring("classpath:".length());
            Resource resource = new ClassPathResource(classpathLocation);
            return resource.getInputStream();
        }

        if (path.startsWith("file:"))
        {
            path = path.substring("file:".length());
        }

        Path filePath = Paths.get(path);

        if (!Files.exists(filePath))
        {
            throw new IllegalArgumentException(
                "Certificate file not found at: %s (resolved from: %s)"
                .formatted(filePath.toAbsolutePath(), rawPath)
            );
        }

        return Files.newInputStream(filePath);
    }

    private static boolean isEffectivelyEmpty (String value)
    {
        final String unresolvedSpringPlaceholder = "${";
        return value == null || value.isBlank() || value.startsWith(unresolvedSpringPlaceholder);
    }
}
