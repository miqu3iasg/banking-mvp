package com.miqu3iasg.banking.compliance.config;

import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

/**
 * Configures the {@code brasilApiWebClient} bean used by {@code BrasilApiComplianceGateway}.
 *
 * <p>Applies the connect timeout at the Netty channel level and the read timeout as a handler, so
 * both come from {@link BrasilApiProperties}. The caller's {@link WebClient.Builder} is cloned to
 * keep Boot's customizers. No base-path or default headers are added beyond the base URL.
 *
 * <p>The gateway still applies its own eight-second {@code block} timeout, which is longer than the
 * default read timeout and therefore rarely the binding limit.
 */
@Configuration
@EnableConfigurationProperties(BrasilApiProperties.class)
public class BrasilApiWebClientConfig {

    /** Optional Boot-provided builder; cloning it preserves installed customizers. */
    private final ObjectProvider<WebClient.Builder> webClientBuilderProvider;

    /**
     * Constructs a BrasilApiWebClientConfig.
     *
     * @param webClientBuilderProviderValue provider of the builder to clone
     */
    public BrasilApiWebClientConfig(
            ObjectProvider<WebClient.Builder> webClientBuilderProviderValue) {
        this.webClientBuilderProvider = webClientBuilderProviderValue;
    }

    /**
     * Creates the BrasilAPI WebClient bean.
     *
     * @param props the BrasilAPI connection properties
     * @return a configured WebClient bound to {@code props.baseUrl()}
     */
    @Bean
    public WebClient brasilApiWebClient(BrasilApiProperties props) {
        WebClient.Builder builder =
                webClientBuilderProvider.getIfAvailable(() -> WebClient.builder());
        var httpClient =
                HttpClient.create()
                        .option(
                                ChannelOption.CONNECT_TIMEOUT_MILLIS,
                                props.connectTimeoutSeconds() * 1000)
                        .doOnConnected(
                                connection ->
                                        connection.addHandlerLast(
                                                new ReadTimeoutHandler(
                                                        props.readTimeoutSeconds(),
                                                        TimeUnit.SECONDS)));

        return builder.clone()
                .baseUrl(props.baseUrl())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }
}
