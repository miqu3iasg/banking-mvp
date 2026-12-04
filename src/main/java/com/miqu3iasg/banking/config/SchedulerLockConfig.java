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
 * <p>Provides a JDBC-based lock provider backed by the {@code shedlock} table. Only methods
 * annotated with {@code @SchedulerLock} take part; currently that is {@code
 * PixExpirationScheduler#expireCharges}. A lock is held at most ten minutes by default, and an
 * annotation may override both bounds.
 *
 * <p>Because the lock lives in PostgreSQL, the guarantee only holds for instances sharing that
 * database.
 */
@Configuration
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")
public class SchedulerLockConfig {

    /**
     * Creates the JDBC lock provider used by {@code @SchedulerLock}.
     *
     * @param dataSource the data source, never {@code null}
     * @return a lock provider backed by the {@code shedlock} table
     */
    @Bean
    public LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(dataSource, "shedlock");
    }
}
