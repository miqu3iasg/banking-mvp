package com.miqu3iasg.banking.shared.outbox;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Class OutboxEventSchedulerTest. */
@ExtendWith(MockitoExtension.class)
class OutboxEventSchedulerTest {
    /** The Scheduler. */
    @Mock private OutboxProcessor outboxProcessor;

    /** The scheduler. */
    private OutboxEventScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new OutboxEventScheduler(outboxProcessor);
    }

    @Test
    void processOutboxEventsShouldDelegateToProcessor() {
        scheduler.processOutboxEvents();

        verify(outboxProcessor, times(1)).poolAndProcess();
    }

    @Test
    void executeShouldDelegateToProcessor() {
        scheduler.execute();

        verify(outboxProcessor, times(1)).poolAndProcess();
    }

    @Test
    void getNameShouldReturnCorrectName() {
        String name = scheduler.getName();

        org.assertj.core.api.Assertions.assertThat(name).isEqualTo("OutboxEventScheduler");
    }

    @Test
    void getCronExpressionShouldReturnFiveMinuteCron() {
        String cronExpression = scheduler.getCronExpression();

        org.assertj.core.api.Assertions.assertThat(cronExpression).isEqualTo("*/5 * * * * *");
    }
}
