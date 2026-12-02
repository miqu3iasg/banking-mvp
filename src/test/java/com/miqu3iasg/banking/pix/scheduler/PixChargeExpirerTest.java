package com.miqu3iasg.banking.pix.scheduler;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.miqu3iasg.banking.pix.domain.PixCharge;
import com.miqu3iasg.banking.pix.repository.PixChargeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Class PixChargeExpirerTest. */
class PixChargeExpirerTest {

    /** The Charge Repository. */
    private PixChargeRepository chargeRepository;

    /** The Expirer. */
    private PixChargeExpirer expirer;

    @BeforeEach
    void setUp() {
        chargeRepository = mock(PixChargeRepository.class);
        expirer = new PixChargeExpirer(chargeRepository);
    }

    @Test
    void expireAndSaveWhenChargeIsValidExpiresAndSaves() {
        PixCharge charge = mock(PixCharge.class);

        expirer.expireAndSave(charge);

        verify(charge).expire();
        verify(chargeRepository).save(charge);
    }
}
