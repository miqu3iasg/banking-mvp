package com.miqu3iasg.banking.config;

import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures ShedLock for distributed scheduler coordination.
 *
 * <p>Provides a JDBC-based lock provider backed by the {@code shedlock} table, ensuring only one
 * instance runs each scheduled job at a time.
 */
@Configuration
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")
public class SchedulerLockConfig {

    /**
     * Creates a JDBC template lock provider.
     *
     * @param dataSource the data source, never {@code null}
     * @return a configured LockProvider
     */
    @Bean
    public LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(dataSource, "shedlock");
    }
}
