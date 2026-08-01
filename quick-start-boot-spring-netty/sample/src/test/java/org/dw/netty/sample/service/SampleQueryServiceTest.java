package org.dw.netty.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.dw.netty.sample.service.SampleSessionService.UserSession;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SampleQueryServiceTest {

    @Mock
    private SampleSessionService sampleSessionService;

    @InjectMocks
    private SampleQueryService sampleQueryService;

    @Test
    void shouldBuildHealthSummaryFromSampleSessionService() {
        when(sampleSessionService.getActiveConnectionCount()).thenReturn(3);
        when(sampleSessionService.getOnlineUserCount()).thenReturn(2);

        Map<String, Object> summary = sampleQueryService.getHealthSummary();

        assertThat(summary).containsEntry("status", "UP");
        assertThat(summary).containsEntry("connections", 3);
        assertThat(summary).containsEntry("onlineUsers", 2);
    }

    @Test
    void shouldBuildConnectionSummaryFromSampleSessionService() {
        when(sampleSessionService.getActiveConnectionCount()).thenReturn(3);
        when(sampleSessionService.getOnlineUsers()).thenReturn(List.of("dw", "dw1"));
        when(sampleSessionService.getOnlineUserCount()).thenReturn(2);

        Map<String, Object> summary = sampleQueryService.getConnectionSummary();

        assertThat(summary).containsEntry("activeConnections", 3);
        assertThat(summary).containsEntry("onlineUsers", List.of("dw", "dw1"));
        assertThat(summary).containsEntry("onlineUserCount", 2);
    }

    @Test
    void shouldBuildUserInfoFromSession() {
        UserSession session = new UserSession("dw", "session-1", "web", "1.0.0", "device-1");
        when(sampleSessionService.getUserSession("dw")).thenReturn(session);

        Map<String, Object> userInfo = sampleQueryService.getUserInfo("dw");

        assertThat(userInfo).containsEntry("username", "dw");
        assertThat(userInfo).containsEntry("sessionId", "session-1");
    }

}
