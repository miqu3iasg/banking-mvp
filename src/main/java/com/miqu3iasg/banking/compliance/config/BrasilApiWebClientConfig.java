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
 * Configures the WebClient for BrasilAPI integration.
 *
 * <p>Provides configurable connect and read timeouts.
 */
@Configuration
@EnableConfigurationProperties(BrasilApiProperties.class)
public class BrasilApiWebClientConfig {

    /** The Web Client Builder Provider. */
    private final ObjectProvider<WebClient.Builder> webClientBuilderProvider;

    /**
     * Constructs a BrasilApiWebClientConfig.
     *
     * @param webClientBuilderProviderValue the webClientBuilderProviderValue.
     */
    public BrasilApiWebClientConfig(
            ObjectProvider<WebClient.Builder> webClientBuilderProviderValue) {
        this.webClientBuilderProvider = webClientBuilderProviderValue;
    }

    /**
     * Creates the BrasilAPI WebClient bean.
     *
     * @param props the Brasil API properties
     * @return a configured WebClient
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
