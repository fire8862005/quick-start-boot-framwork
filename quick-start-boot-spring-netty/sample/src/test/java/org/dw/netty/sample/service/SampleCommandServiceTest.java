package org.dw.netty.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.dw.netty.sample.message.ChatMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SampleCommandServiceTest {

    @Mock
    private ChatService chatService;

    @Mock
    private SampleAccountService sampleAccountService;

    @Mock
    private SampleSessionService sampleSessionService;

    @InjectMocks
    private SampleCommandService sampleCommandService;

    @Test
    void shouldValidateDirectMessageInputInCommandService() {
        assertThatThrownBy(() -> sampleCommandService.sendDirectMessage(null, "dw1", "hello"))
                .isInstanceOf(SampleRequestException.class)
                .satisfies(ex -> assertThat(((SampleRequestException) ex).getResponseBody())
                        .containsEntry("error", "发送者不能为空"));
    }

    @Test
    void shouldRejectDirectMessageWhenSenderOffline() {
        when(sampleSessionService.isUserOnline("dw")).thenReturn(false);

        assertThatThrownBy(() -> sampleCommandService.sendDirectMessage("dw", "dw1", "hello"))
                .isInstanceOf(SampleRequestException.class)
                .satisfies(ex -> assertThat(((SampleRequestException) ex).getResponseBody())
                        .containsEntry("error", "发送者不在线")
                        .containsEntry("sender", "dw"));
    }

    @Test
    void shouldRejectDirectMessageWhenTargetUserOffline() {
        when(sampleSessionService.isUserOnline("dw")).thenReturn(true);
        when(chatService.sendPrivateMessage(any(ChatMessage.class))).thenReturn(false);

        assertThatThrownBy(() -> sampleCommandService.sendDirectMessage("dw", "dw1", "hello"))
                .isInstanceOf(SampleRequestException.class)
                .satisfies(ex -> assertThat(((SampleRequestException) ex).getResponseBody())
                        .containsEntry("error", "目标用户不在线")
                        .containsEntry("sender", "dw")
                        .containsEntry("targetUser", "dw1"));

        verify(chatService).sendPrivateMessage(any(ChatMessage.class));
    }

    @Test
    void shouldReturnSuccessWhenDirectMessageDelivered() {
        when(sampleSessionService.isUserOnline("dw")).thenReturn(true);
        when(chatService.sendPrivateMessage(any(ChatMessage.class))).thenReturn(true);

        Map<String, Object> response = sampleCommandService.sendDirectMessage("dw", "dw1", "hello");

        verify(chatService).sendPrivateMessage(any(ChatMessage.class));
        assertThat(response)
                .containsEntry("success", true)
                .containsEntry("message", "消息发送成功")
                .containsEntry("sender", "dw")
                .containsEntry("targetUser", "dw1")
                .containsKeys("messageId", "timestamp");
    }

    @Test
    void shouldRejectBroadcastWhenSenderOffline() {
        when(sampleSessionService.isUserOnline("dw")).thenReturn(false);

        assertThatThrownBy(() -> sampleCommandService.broadcastMessage("dw", "hello"))
                .isInstanceOf(SampleRequestException.class)
                .satisfies(ex -> assertThat(((SampleRequestException) ex).getResponseBody())
                        .containsEntry("error", "发送者不在线")
                        .containsEntry("username", "dw"));
    }

    @Test
    void shouldReturnSuccessWhenBroadcastDelivered() {
        when(sampleSessionService.isUserOnline("dw")).thenReturn(true);

        Map<String, Object> response = sampleCommandService.broadcastMessage("dw", "hello");

        verify(chatService).broadcastMessage(any(ChatMessage.class));
        assertThat(response)
                .containsEntry("success", true)
                .containsEntry("message", "广播消息发送成功")
                .containsKeys("messageId", "timestamp");
    }

    @Test
    void shouldBuildUnsupportedUserResponseForMockLogin() {
        when(sampleAccountService.getSamplePassword("nobody")).thenReturn(null);
        when(sampleAccountService.getSupportedUsernames()).thenReturn(List.of("dw", "dw1"));

        assertThatThrownBy(() -> sampleCommandService.mockLogin("nobody"))
                .isInstanceOf(SampleRequestException.class)
                .satisfies(ex -> assertThat(((SampleRequestException) ex).getResponseBody())
                        .containsEntry("error", "示例账号不存在")
                        .containsEntry("supportedUsers", List.of("dw", "dw1")));
    }

    @Test
    void shouldDelegateForceLogoutToSessionService() {
        when(sampleSessionService.sendMessageToUser(eq("dw"), any())).thenReturn(true);

        Map<String, Object> response = sampleCommandService.forceLogout("dw");

        verify(sampleSessionService).sendMessageToUser(eq("dw"), any());
        verify(sampleSessionService).logout("dw");
        assertThat(response).containsEntry("success", true);
        assertThat(response).containsEntry("username", "dw");
    }

    @Test
    void shouldRejectForceLogoutWhenUserOffline() {
        when(sampleSessionService.sendMessageToUser(eq("dw"), any())).thenReturn(false);

        assertThatThrownBy(() -> sampleCommandService.forceLogout("dw"))
                .isInstanceOf(SampleRequestException.class)
                .satisfies(ex -> assertThat(((SampleRequestException) ex).getResponseBody())
                        .containsEntry("error", "示例用户不在线")
                        .containsEntry("username", "dw"));

        verify(sampleSessionService, never()).logout("dw");
    }

    @Test
    void shouldBroadcastMockLoginAndRegisterSession() {
        when(sampleAccountService.getSamplePassword("dw")).thenReturn("123");

        Map<String, Object> response = sampleCommandService.mockLogin("dw");

        verify(sampleSessionService).broadcast(any());
        verify(sampleSessionService).registerMockSession("dw", "web", "1.0.0", "test-device");
        assertThat(response).containsEntry("success", true);
        assertThat(response).containsEntry("username", "dw");
    }
}
