package com.miqu3iasg.banking.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Class WebhookIpAllowlistTest. */
class WebhookIpAllowlistTest {

    /** The Allowlist. */
    private WebhookIpAllowlist allowlist;

    @BeforeEach
    void setUp() {
        allowlist = new WebhookIpAllowlist("34.193.116.226,10.0.0.0/8,192.168.0.0/16");
    }

    @Test
    void isAllowed_whenIpIsInList_thenReturnsTrue() {
        assertThat(allowlist.isAllowed("34.193.116.226")).isTrue();
        assertThat(allowlist.isAllowed("10.0.0.1")).isTrue();
        assertThat(allowlist.isAllowed("192.168.1.100")).isTrue();
    }

    @Test
    void isAllowed_whenIpIsNotInList_thenReturnsFalse() {
        assertThat(allowlist.isAllowed("1.2.3.4")).isFalse();
        assertThat(allowlist.isAllowed("8.8.8.8")).isFalse();
    }

    @Test
    void isAllowed_whenIpIsNull_thenReturnsFalse() {
        assertThat(allowlist.isAllowed(null)).isFalse();
    }

    @Test
    void isAllowed_whenListIsEmpty_thenReturnsFalse() {
        allowlist = new WebhookIpAllowlist("");
        assertThat(allowlist.isAllowed("34.193.116.226")).isFalse();
    }
}
