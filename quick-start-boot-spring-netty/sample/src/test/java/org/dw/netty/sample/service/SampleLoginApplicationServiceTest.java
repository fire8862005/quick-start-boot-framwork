package org.dw.netty.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.dw.netty.sample.service.SampleSessionService.UserSession;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SampleLoginApplicationServiceTest {

    @Mock
    private SampleAccountService sampleAccountService;

    @Mock
    private SampleSessionService sampleSessionService;

    @InjectMocks
    private SampleLoginApplicationService sampleLoginApplicationService;

    @Test
    void shouldBuildSuccessResponseFromSampleLoginFlow() {
        LoginMessage message = new LoginMessage("dw", "123", "web");
        message.setClientVersion("1.0.0");
        message.setDeviceId("device-1");

        UserSession session = new UserSession("dw", "session-1", "web", "1.0.0", "device-1");
        when(sampleAccountService.authenticate("dw", "123")).thenReturn(true);
        when(sampleSessionService.registerLoginSession("dw", "conn-1", "web", "1.0.0", "device-1"))
                .thenReturn(session);
        when(sampleSessionService.getOnlineUsers()).thenReturn(List.of("dw", "dw1"));

        ResponseMessage response = sampleLoginApplicationService.handleLogin(message, "conn-1");

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getRequestId()).isEqualTo(message.getId());
        assertThat(response.getData()).containsEntry("sessionId", "session-1");
        assertThat(response.getData()).containsEntry("onlineUsers", List.of("dw", "dw1"));
        verify(sampleSessionService).registerLoginSession("dw", "conn-1", "web", "1.0.0", "device-1");
    }

    @Test
    void shouldReturnErrorWhenConnectionIdMissing() {
        LoginMessage message = new LoginMessage("dw", "123", "web");
        when(sampleAccountService.authenticate("dw", "123")).thenReturn(true);

        ResponseMessage response = sampleLoginApplicationService.handleLogin(message, null);

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.getCode()).isEqualTo("500");
        assertThat(response.getMessage()).isEqualTo("未获取到真实连接ID");
    }
}
