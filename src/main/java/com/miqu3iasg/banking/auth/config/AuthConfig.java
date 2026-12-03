package com.miqu3iasg.banking.auth.config;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionHandler;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.reactive.function.client.WebClient;

/** Class AuthConfig. */
@Configuration
@EnableAsync
@EnableConfigurationProperties(AuthProperties.class)
public class AuthConfig implements AsyncConfigurer {

    /** The Web Client Builder Provider. */
    private final ObjectProvider<WebClient.Builder> webClientBuilderProvider;

    public AuthConfig(ObjectProvider<WebClient.Builder> webClientBuilderProviderValue) {
        this.webClientBuilderProvider = webClientBuilderProviderValue;
    }

    @Bean("hibpWebClient")
    public WebClient hibpWebClient() {
        WebClient.Builder builder =
                webClientBuilderProvider.getIfAvailable(() -> WebClient.builder());
        return builder.clone().baseUrl("https://api.pwnedpasswords.com").build();
    }

    @Bean(name = "authTaskExecutor")
    public Executor authTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("auth-async-");
        executor.setRejectedExecutionHandler(
                new RejectedExecutionHandler() {
                    @Override
                    public void rejectedExecution(
                            Runnable r, java.util.concurrent.ThreadPoolExecutor pool) {
                        org.slf4j.LoggerFactory.getLogger(AuthConfig.class)
                                .error(
                                        "Audit log task rejected — queue full. Increase pool size or investigate DB performance.");
                        // Run the task in the calling thread to ensure audit events are not lost
                        r.run();
                    }
                });
        executor.initialize();
        return executor;
    }

    @Override
    public Executor getAsyncExecutor() {
        return authTaskExecutor();
    }
}
