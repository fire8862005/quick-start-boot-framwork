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
import java.util.concurrent.CompletableFuture;

import org.dw.netty.api.message.BatchSendResult;
import org.dw.netty.api.message.BroadcastResult;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.api.message.SendRoute;
import org.dw.netty.api.message.SendStatus;
import org.dw.netty.api.message.SendTargetType;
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
            .satisfies(ex -> assertThat(((SampleRequestException) ex).getResponseBody()).containsEntry("error",
                    "发送者不能为空"));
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
        when(chatService.sendPrivateMessage(any(ChatMessage.class))).thenReturn(failedDelivery("dw1"));

        assertThatThrownBy(() -> sampleCommandService.sendDirectMessage("dw", "dw1", "hello")
            .toCompletableFuture()
            .join())
                .hasCauseInstanceOf(SampleRequestException.class)
                .satisfies(ex -> assertThat(((SampleRequestException) ex.getCause()).getResponseBody())
                        .containsEntry("error", "目标用户不在线")
                        .containsEntry("sender", "dw")
                        .containsEntry("targetUser", "dw1"));

        verify(chatService).sendPrivateMessage(any(ChatMessage.class));
    }

    @Test
    void shouldReturnSuccessWhenDirectMessageDelivered() {
        when(sampleSessionService.isUserOnline("dw")).thenReturn(true);
        when(chatService.sendPrivateMessage(any(ChatMessage.class))).thenReturn(successfulDelivery("dw1"));

        Map<String, Object> response = sampleCommandService.sendDirectMessage("dw", "dw1", "hello")
            .toCompletableFuture()
            .join();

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
        when(chatService.broadcastMessage(any(ChatMessage.class)))
            .thenReturn(CompletableFuture.completedFuture(new BatchSendResult(List.of())));

        Map<String, Object> response = sampleCommandService.broadcastMessage("dw", "hello")
            .toCompletableFuture()
            .join();

        verify(chatService).broadcastMessage(any(ChatMessage.class));
        assertThat(response)
                .containsEntry("success", true)
                .containsEntry("message", "广播消息发送成功")
                .containsKeys("messageId", "timestamp");
    }

    @Test
    void shouldRejectBroadcastWhenAnyDeliveryFails() {
        when(sampleSessionService.isUserOnline("dw")).thenReturn(true);
        when(chatService.broadcastMessage(any(ChatMessage.class)))
            .thenReturn(CompletableFuture.completedFuture(new BatchSendResult(
                    List.of(SendResult.failed("dw1", SendTargetType.ALIAS, SendRoute.LOCAL, SendStatus.FAILED,
                            "write failed")))));

        assertThatThrownBy(() -> sampleCommandService.broadcastMessage("dw", "hello").toCompletableFuture().join())
            .hasCauseInstanceOf(SampleRequestException.class)
            .satisfies(ex -> assertThat(((SampleRequestException) ex.getCause()).getResponseBody())
                .containsEntry("error", "部分广播消息投递失败")
                .containsEntry("attemptedCount", 1)
                .containsEntry("succeededCount", 0L));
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
        when(sampleSessionService.sendMessageToUser(eq("dw"), any())).thenReturn(successfulDelivery("dw"));

        Map<String, Object> response = sampleCommandService.forceLogout("dw").toCompletableFuture().join();

        verify(sampleSessionService).sendMessageToUser(eq("dw"), any());
        verify(sampleSessionService).logout("dw");
        assertThat(response).containsEntry("success", true);
        assertThat(response).containsEntry("username", "dw");
    }

    @Test
    void shouldLogoutOnlyAfterNotificationDeliverySucceeds() {
        CompletableFuture<SendResult> pendingDelivery = new CompletableFuture<>();
        when(sampleSessionService.sendMessageToUser(eq("dw"), any())).thenReturn(pendingDelivery);

        CompletableFuture<Map<String, Object>> response = sampleCommandService.forceLogout("dw").toCompletableFuture();

        assertThat(response).isNotDone();
        verify(sampleSessionService, never()).logout("dw");

        pendingDelivery.complete(SendResult.succeeded("dw", SendTargetType.ALIAS, SendRoute.LOCAL));

        assertThat(response.join()).containsEntry("success", true);
        verify(sampleSessionService).logout("dw");
    }

    @Test
    void shouldRejectForceLogoutWhenUserOffline() {
        when(sampleSessionService.sendMessageToUser(eq("dw"), any())).thenReturn(failedDelivery("dw"));

        assertThatThrownBy(() -> sampleCommandService.forceLogout("dw").toCompletableFuture().join())
                .hasCauseInstanceOf(SampleRequestException.class)
                .satisfies(ex -> assertThat(((SampleRequestException) ex.getCause()).getResponseBody())
                        .containsEntry("error", "示例用户不在线")
                        .containsEntry("username", "dw"));

        verify(sampleSessionService, never()).logout("dw");
    }

    @Test
    void shouldBroadcastMockLoginAndRegisterSession() {
        when(sampleAccountService.getSamplePassword("dw")).thenReturn("123");
        when(sampleSessionService.broadcast(any()))
            .thenReturn(CompletableFuture.completedFuture(new BroadcastResult(0, 0, 0, 0, List.of())));

        Map<String, Object> response = sampleCommandService.mockLogin("dw").toCompletableFuture().join();

        verify(sampleSessionService).broadcast(any());
        verify(sampleSessionService).registerMockSession("dw", "web", "1.0.0", "test-device");
        assertThat(response).containsEntry("success", true);
        assertThat(response).containsEntry("username", "dw");
    }

    private CompletableFuture<SendResult> successfulDelivery(String target) {
        return CompletableFuture.completedFuture(SendResult.succeeded(target, SendTargetType.ALIAS, SendRoute.LOCAL));
    }

    private CompletableFuture<SendResult> failedDelivery(String target) {
        return CompletableFuture.completedFuture(
                SendResult.failed(target, SendTargetType.ALIAS, SendRoute.NONE, SendStatus.TARGET_NOT_FOUND, "用户不在线"));
    }

}
