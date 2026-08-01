package org.dw.netty.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.dw.netty.sample.message.HeartbeatMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SampleHeartbeatApplicationServiceTest {

    @Mock
    private SampleClientStateService sampleClientStateService;

    @Mock
    private SampleSessionService sampleSessionService;

    @InjectMocks
    private SampleHeartbeatApplicationService sampleHeartbeatApplicationService;

    @Test
    void shouldReplyByClientAliasWhenBindingSucceeds() {
        HeartbeatMessage message = new HeartbeatMessage("client-1", "1.0.0");
        when(sampleSessionService.bindClientConnection("client-1", "conn-1")).thenReturn(true);

        SampleReplyPlan replyPlan = sampleHeartbeatApplicationService.handleHeartbeat(message, "conn-1");

        verify(sampleClientStateService).updateClientStatus("client-1", "alive");
        verify(sampleClientStateService).updateClientVersion("client-1", "1.0.0");
        assertThat(replyPlan.getRouteType()).isEqualTo(SampleReplyPlan.RouteType.CLIENT_ID_ALIAS);
        assertThat(replyPlan.getTarget()).isEqualTo("client-1");
        assertThat(replyPlan.getResponseMessage().isSuccess()).isTrue();
    }

    @Test
    void shouldFallbackToCurrentConnectionWhenConnectionIdMissing() {
        HeartbeatMessage message = new HeartbeatMessage("client-1", "1.0.0");

        SampleReplyPlan replyPlan = sampleHeartbeatApplicationService.handleHeartbeat(message, null);

        verify(sampleClientStateService).updateClientStatus("client-1", "alive");
        verify(sampleClientStateService).updateClientVersion("client-1", "1.0.0");
        verify(sampleSessionService, never()).bindClientConnection("client-1", null);
        assertThat(replyPlan.getRouteType()).isEqualTo(SampleReplyPlan.RouteType.CURRENT_CONNECTION);
        assertThat(replyPlan.getResponseMessage().isSuccess()).isTrue();
    }

}
