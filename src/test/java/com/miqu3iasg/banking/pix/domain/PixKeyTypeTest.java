package com.miqu3iasg.banking.pix.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Locale-independence tests for PIX key type parsing and email normalisation. */
class PixKeyTypeTest {

    @Test
    void fromStringIgnoresDefaultLocale() {
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            assertThat(PixKeyType.fromString("email")).isEqualTo(PixKeyType.EMAIL);
            assertThat(PixKeyType.fromString("RANDOM")).isEqualTo(PixKeyType.RANDOM);
            assertThatThrownBy(() -> PixKeyType.fromString("evp"))
                    .isInstanceOf(IllegalArgumentException.class);
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void emailNormalisationIgnoresDefaultLocale() {
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            PixKey key =
                    PixKey.register(
                            UUID.randomUUID(), PixKeyType.EMAIL, " INFO@EXAMPLE.COM ");
            assertThat(key.getValue()).isEqualTo("info@example.com");
        } finally {
            Locale.setDefault(previous);
        }
    }
}
