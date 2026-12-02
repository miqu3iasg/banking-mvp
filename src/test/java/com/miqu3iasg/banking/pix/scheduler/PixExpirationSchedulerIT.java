package com.miqu3iasg.banking.pix.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.pix.domain.PixCharge;
import com.miqu3iasg.banking.pix.domain.PixChargeStatus;
import com.miqu3iasg.banking.pix.repository.PixChargeRepository;
import com.miqu3iasg.banking_mvp.shared.support.AbstractIntegrationTestSupport;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Class PixExpirationSchedulerIT. */
class PixExpirationSchedulerIT extends AbstractIntegrationTestSupport {

    /** The Charge Repository. */
    @Autowired private PixChargeRepository chargeRepository;

    /** The accountRepository. */
    @Autowired private AccountRepository accountRepository;

    /** The scheduler. */
    @Autowired private PixExpirationScheduler scheduler;

    /** The jdbcTemplate. */
    @Autowired private JdbcTemplate jdbcTemplate;

    /** The entityManager. */
    @Autowired private EntityManager entityManager;

    @BeforeEach
    void cleanUp() {
        chargeRepository.deleteAll();
        accountRepository.deleteAll();
        jdbcTemplate.execute("DELETE FROM shedlock");
    }

    private UUID insertExpiredCharge() {
        var accountId = openChecking(CPF_1).id();

        var txid = "txid-" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);

        var now = Instant.now();

        PixCharge charge =
                PixCharge.create(
                        accountId,
                        new BigDecimal("100.00"),
                        "Test User",
                        "52998224725",
                        txid,
                        3600);
        charge.enrichWithProviderData(txid, "qr-code", "copy-paste");
        charge = chargeRepository.save(charge);

        jdbcTemplate.update(
                "UPDATE pix_charges SET expires_at = ? WHERE id = ?",
                Timestamp.from(now.minusSeconds(3600)),
                charge.getId());
        entityManager.clear();

        return charge.getId();
    }

    private UUID insertValidPendingCharge() {
        var accountId = openChecking(CPF_2).id();

        var txid = "txid-" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);

        PixCharge charge =
                PixCharge.create(
                        accountId,
                        new BigDecimal("50.00"),
                        "Test User",
                        "87748248800",
                        txid,
                        86400);
        charge.enrichWithProviderData(txid, "qr-code", "copy-paste");
        charge = chargeRepository.save(charge);

        return charge.getId();
    }

    @Test
    void expireChargesWhenChargeIsExpiredTransitionsToExpiredStatus() {
        UUID expiredChargeId = insertExpiredCharge();

        scheduler.expirePendingCharges();

        PixCharge updated = chargeRepository.findById(expiredChargeId).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PixChargeStatus.EXPIRED);
    }

    @Test
    void expireChargesWhenChargeIsNotExpiredRemainsPending() {
        UUID validChargeId = insertValidPendingCharge();

        scheduler.expirePendingCharges();

        PixCharge updated = chargeRepository.findById(validChargeId).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PixChargeStatus.PENDING);
    }

    @Test
    void expireChargesWhenRunTwiceSecondRunIsNoOp() {
        UUID expiredChargeId = insertExpiredCharge();

        scheduler.expirePendingCharges();
        scheduler.expirePendingCharges();

        PixCharge updated = chargeRepository.findById(expiredChargeId).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PixChargeStatus.EXPIRED);

        Long expiredCount =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM pix_charges WHERE status = 'EXPIRED'", Long.class);
        assertThat(expiredCount).isEqualTo(1);
    }
}
