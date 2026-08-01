package org.dw.netty.sample.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SampleClientStateServiceTest {

    private final SampleClientStateService sampleClientStateService = new SampleClientStateService();

    @Test
    void shouldStoreClientStatusAndVersionSeparatelyFromUserSessions() {
        sampleClientStateService.updateClientStatus("client-1", "alive");
        sampleClientStateService.updateClientVersion("client-1", "1.0.0");

        SampleClientStateService.ClientInfo clientInfo = sampleClientStateService.getClientInfo("client-1");

        assertThat(clientInfo).isNotNull();
        assertThat(clientInfo.getClientId()).isEqualTo("client-1");
        assertThat(clientInfo.getStatus()).isEqualTo("alive");
        assertThat(clientInfo.getVersion()).isEqualTo("1.0.0");
        assertThat(clientInfo.getLastUpdateTime()).isPositive();
    }

}
