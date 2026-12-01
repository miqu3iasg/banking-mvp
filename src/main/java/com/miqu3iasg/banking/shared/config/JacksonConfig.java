package com.miqu3iasg.banking.shared.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures the ObjectMapper bean with the JavaTimeModule for JSR-310 date and time type support.
 */
@Configuration
public class JacksonConfig {

    /**
     * Creates an ObjectMapper with the JavaTimeModule registered.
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
