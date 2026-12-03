package com.miqu3iasg.banking.boleto.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Class BoletoFaultCodeTest. */
class BoletoFaultCodeTest {

    /** The Fault Code Pattern. */
    private static final Pattern FAULT_CODE_PATTERN = Pattern.compile("^BANKING_BOLETO_\\d{3}$");

    @Test
    void allFaultCodesFollowStandardizedPrefixPattern() {
        for (BoletoFaultCode code : BoletoFaultCode.values()) {
            assertThat(code.getCode())
                    .as("Fault code for %s", code.name())
                    .matches(FAULT_CODE_PATTERN);
        }
    }

    @Test
    void faultCodePatternIsConsistentWithOtherDomains() {
        // All boleto fault codes must follow BANKING_BOLETO_XXX (3-digit sequence)
        assertThat(BoletoFaultCode.BOLETO_NOT_FOUND.getCode()).isEqualTo("BANKING_BOLETO_001");
        assertThat(BoletoFaultCode.BOLETO_GATEWAY_ERROR.getCode()).isEqualTo("BANKING_BOLETO_002");
        assertThat(BoletoFaultCode.INVALID_BOLETO_STATE_TRANSITION.getCode())
                .isEqualTo("BANKING_BOLETO_003");
        assertThat(BoletoFaultCode.BOLETO_ALREADY_PAID.getCode()).isEqualTo("BANKING_BOLETO_004");
        assertThat(BoletoFaultCode.BOLETO_ALREADY_EXPIRED.getCode())
                .isEqualTo("BANKING_BOLETO_005");
    }
}
