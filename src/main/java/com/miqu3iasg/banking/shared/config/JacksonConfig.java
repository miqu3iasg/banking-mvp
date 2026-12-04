package com.miqu3iasg.banking.shared.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures the {@link ObjectMapper} bean used for JSON serialization.
 *
 * <p>Creates a plain mapper with only {@link JavaTimeModule} registered for JSR-310 types. Because
 * this bean replaces Spring Boot's auto-configured mapper, Boot's Jackson defaults (for example
 * ignoring unknown properties) are not applied.
 */
@Configuration
public class JacksonConfig {

    /**
     * Creates an ObjectMapper with the JavaTimeModule registered.
     *
     * <p>The mapper is not built from Boot's {@code Jackson2ObjectMapperBuilder}, so application
     * properties under {@code spring.jackson.*} do not configure it.
     *
     * @return a configured ObjectMapper
     */
    @Bean
    public ObjectMapper objectMapper() {
        ObjectMapper objectMapper = new ObjectMapper();

        JavaTimeModule module = new JavaTimeModule();

        objectMapper.registerModule(module);

        return objectMapper;
    }
}
