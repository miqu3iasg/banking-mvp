package com.miqu3iasg.banking.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

/**
 * Verifies production configuration in {@code application-prod.properties}.
 *
 * <h2>Test Conditions</h2>
 *
 * <ul>
 *   <li><b>No external dependencies:</b> Tests read a file from the classpath/resources.
 *   <li><b>Isolation:</b> Each test reads the file independently and can run in any order.
 * </ul>
 */
class ApplicationProdPropertiesTest {

    /** The Prod Properties. */
    private static final Path PROD_PROPERTIES =
            Paths.get("src/main/resources/application-prod.properties");

    @Test
    void hikariCpSizingFormulaIsDocumented() throws Exception {
        var content = Files.readString(PROD_PROPERTIES);

        // The comment must document the sizing formula: max_connections - reserved,
        // accounting for webhook concurrency.
        assertThat(content)
                .contains("max_connections")
                .contains("reserved")
                .contains("superuser")
                .contains("maintenance")
                .contains("webhook");
    }

    @Test
    void hikariCpConnectionTimeoutAndIdleTimeoutAreConfigured() throws Exception {
        var content = Files.readString(PROD_PROPERTIES);

        assertThat(content)
                .contains("spring.datasource.hikari.connection-timeout")
                .contains("spring.datasource.hikari.idle-timeout");
    }
}
