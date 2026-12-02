package com.miqu3iasg.banking.shared.idempotency;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Class IdempotencyPurgeSchedulerTest. */
@ExtendWith(MockitoExtension.class)
class IdempotencyPurgeSchedulerTest {
    /** The Scheduler. */
    @Mock private IdempotencyService idempotencyService;

    /** The scheduler. */
    private IdempotencyPurgeScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new IdempotencyPurgeScheduler(idempotencyService);
    }

    @Test
    void purgeExpiredKeysShouldDelegateToService() {
        scheduler.purgeExpiredKeys();

        verify(idempotencyService, times(1)).purgeExpiredKeysInternal();
    }

    @Test
    void executeShouldDelegateToService() {
        scheduler.execute();

        verify(idempotencyService, times(1)).purgeExpiredKeysInternal();
    }

    @Test
    void getNameShouldReturnCorrectName() {
        String name = scheduler.getName();

        org.assertj.core.api.Assertions.assertThat(name).isEqualTo("IdempotencyPurgeScheduler");
    }

    @Test
    void getCronExpressionShouldReturnMidnightCron() {
        String cronExpression = scheduler.getCronExpression();

        org.assertj.core.api.Assertions.assertThat(cronExpression).isEqualTo("0 0 0 * * *");
    }
}
