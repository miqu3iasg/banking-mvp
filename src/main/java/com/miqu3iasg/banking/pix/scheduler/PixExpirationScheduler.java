package com.miqu3iasg.banking.pix.scheduler;

import com.miqu3iasg.banking.pix.domain.PixCharge;
import com.miqu3iasg.banking.pix.metrics.PixMetrics;
import com.miqu3iasg.banking.pix.repository.PixChargeRepository;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled job that transitions overdue PENDING PIX charges to EXPIRED.
 *
 * <p>Runs once per day at 02:00 UTC to process charges whose expiresAt timestamp has passed without
 * payment confirmation. Processes in batches to avoid memory issues. Each charge is expired and
 * saved in its own transaction (via {@link PixChargeExpirer}) so a failure on one charge does not
 * roll back the others.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class PixExpirationScheduler {

    /** The Page Size. */
    private static final int PAGE_SIZE = 1000;

    /** The Charge Repository. */
    private final PixChargeRepository chargeRepository;

    /** The Charge Expirer. */
    private final PixChargeExpirer chargeExpirer;

    /** The Pix Metrics. */
    private final PixMetrics pixMetrics;

    @Scheduled(cron = "0 0 2 * * *", zone = "UTC")
    @SchedulerLock(
            name = "pixExpirationScheduler",
            lockAtMostFor = "PT30M",
            lockAtLeastFor = "PT1M")
    public void expireCharges() {
        expirePendingCharges();
    }

    /**
     * Transitions overdue PENDING PIX charges to EXPIRED.
     *
     * <p>Unlike {@link #expireCharges()}, this method has no scheduling or locking annotations, so
     * it can be invoked directly in tests without ShedLock interference.
     */
    public void expirePendingCharges() {
        var now = Instant.now();
        log.info("PIX charge expiration scheduler started for now={}", now);

        int totalExpired = 0;

        int totalFailed = 0;
        Page<PixCharge> expiredPage;
        Pageable pageable = PageRequest.of(0, PAGE_SIZE);
        UUID afterId = null;

        do {
            expiredPage = chargeRepository.findExpiredPendingCharges(now, afterId, pageable);

            for (PixCharge charge : expiredPage.getContent()) {
                try {
                    chargeExpirer.expireAndSave(charge);
                    totalExpired++;
                    log.info(
                            "Expired PIX charge: id={} accountId={} amount={}",
                            charge.getId(),
                            charge.getAccountId(),
                            charge.getAmount());
                } catch (Exception e) {
                    totalFailed++;
                    log.error(
                            "Failed to expire PIX charge id={}: {}",
                            charge.getId(),
                            e.getMessage(),
                            e);
                }
            }

            if (!expiredPage.getContent().isEmpty()) {
                afterId = expiredPage.getContent().getLast().getId();
            }

        } while (expiredPage.hasNext());

        pixMetrics.recordChargesExpired(totalExpired);
        log.info(
                "PIX charge expiration scheduler completed: expired={} failed={} charges",
                totalExpired,
                totalFailed);
    }
}
