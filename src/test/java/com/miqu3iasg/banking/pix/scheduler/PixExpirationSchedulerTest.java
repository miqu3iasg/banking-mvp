package com.miqu3iasg.banking.pix.scheduler;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.miqu3iasg.banking.pix.domain.PixCharge;
import com.miqu3iasg.banking.pix.metrics.PixMetrics;
import com.miqu3iasg.banking.pix.repository.PixChargeRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/** Class PixExpirationSchedulerTest. */
class PixExpirationSchedulerTest {

    /** The Charge Repository. */
    private PixChargeRepository chargeRepository;

    /** The Charge Expirer. */
    private PixChargeExpirer chargeExpirer;

    /** The Pix Metrics. */
    private PixMetrics pixMetrics;

    /** The Scheduler. */
    private PixExpirationScheduler scheduler;

    @BeforeEach
    void setUp() {
        chargeRepository = mock(PixChargeRepository.class);
        chargeExpirer = mock(PixChargeExpirer.class);
        pixMetrics = mock(PixMetrics.class);
        scheduler = new PixExpirationScheduler(chargeRepository, chargeExpirer, pixMetrics);
    }

    private PixCharge createExpiredCharge(UUID id) {
        PixCharge charge = mock(PixCharge.class);
        when(charge.getId()).thenReturn(id);
        when(charge.getAccountId()).thenReturn(UUID.randomUUID());
        when(charge.getAmount()).thenReturn(new BigDecimal("100.00"));
        return charge;
    }

    @Test
    void expireChargesWhenExpiredPendingChargesExistDelegatesToExpirer() {
        PixCharge expiredCharge = createExpiredCharge(UUID.randomUUID());
        Page<PixCharge> page = new PageImpl<>(List.of(expiredCharge));
        when(chargeRepository.findExpiredPendingCharges(
                        any(Instant.class), any(), any(Pageable.class)))
                .thenReturn(page)
                .thenReturn(new PageImpl<>(List.of()));

        scheduler.expireCharges();

        verify(chargeExpirer).expireAndSave(expiredCharge);
    }

    @Test
    void expireChargesWhenChargesExpiredRecordsMetricsForSuccessfulExpirations() {
        PixCharge expiredCharge = createExpiredCharge(UUID.randomUUID());
        Page<PixCharge> page = new PageImpl<>(List.of(expiredCharge));
        when(chargeRepository.findExpiredPendingCharges(
                        any(Instant.class), any(), any(Pageable.class)))
                .thenReturn(page)
                .thenReturn(new PageImpl<>(List.of()));

        scheduler.expireCharges();

        verify(pixMetrics).recordChargesExpired(1);
    }

    @Test
    void expireChargesWhenExpirerFailsContinuesProcessingAndCountsOnlySuccesses() {
        PixCharge failingCharge = createExpiredCharge(UUID.randomUUID());

        PixCharge validCharge = createExpiredCharge(UUID.randomUUID());

        Page<PixCharge> page = new PageImpl<>(List.of(failingCharge, validCharge));
        when(chargeRepository.findExpiredPendingCharges(
                        any(Instant.class), any(), any(Pageable.class)))
                .thenReturn(page)
                .thenReturn(new PageImpl<>(List.of()));
        doThrow(new RuntimeException("DB constraint violation"))
                .when(chargeExpirer)
                .expireAndSave(failingCharge);

        assertThatCode(() -> scheduler.expireCharges()).doesNotThrowAnyException();

        verify(chargeExpirer).expireAndSave(validCharge);
        verify(pixMetrics).recordChargesExpired(1);
    }

    @Test
    void expireChargesWhenMoreResultsExistRequestsNextPage() {
        PixCharge charge1 = createExpiredCharge(UUID.randomUUID());

        PixCharge charge2 = createExpiredCharge(UUID.randomUUID());

        Page<PixCharge> page1 = new PageImpl<>(List.of(charge1), PageRequest.of(0, 1), 2);
        Page<PixCharge> page2 = new PageImpl<>(List.of(charge2), PageRequest.of(1, 1), 2);

        when(chargeRepository.findExpiredPendingCharges(
                        any(Instant.class), any(), any(Pageable.class)))
                .thenReturn(page1)
                .thenReturn(page2);

        scheduler.expireCharges();

        verify(chargeRepository, times(2))
                .findExpiredPendingCharges(any(Instant.class), any(), any(Pageable.class));
        ArgumentCaptor<UUID> afterIdCaptor = ArgumentCaptor.forClass(UUID.class);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(chargeRepository, times(2))
                .findExpiredPendingCharges(
                        any(Instant.class), afterIdCaptor.capture(), pageableCaptor.capture());
        org.assertj.core.api.Assertions.assertThat(afterIdCaptor.getAllValues().get(0)).isNull();
        org.assertj.core.api.Assertions.assertThat(afterIdCaptor.getAllValues().get(1))
                .isEqualTo(charge1.getId());
        org.assertj.core.api.Assertions.assertThat(
                        pageableCaptor.getAllValues().stream().map(Pageable::getPageNumber))
                .containsOnly(0);
        verify(pixMetrics).recordChargesExpired(2);
    }

    @Test
    void expireChargesWhenNoExpiredChargesRecordsZeroMetrics() {
        when(chargeRepository.findExpiredPendingCharges(
                        any(Instant.class), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        scheduler.expireCharges();

        verify(pixMetrics).recordChargesExpired(0);
    }
}
