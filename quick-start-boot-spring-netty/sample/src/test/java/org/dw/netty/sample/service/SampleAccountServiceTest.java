package org.dw.netty.sample.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SampleAccountServiceTest {

    private final SampleAccountService sampleAccountService = new SampleAccountService();

    @Test
    void shouldAuthenticateBuiltInSampleAccounts() {
        assertThat(sampleAccountService.authenticate("dw", "123")).isTrue();
        assertThat(sampleAccountService.authenticate("dw", "bad")).isFalse();
        assertThat(sampleAccountService.getSamplePassword("dw1")).isEqualTo("456");
        assertThat(sampleAccountService.getSupportedUsernames()).contains("dw", "dw1", "dw2");
    }

}
