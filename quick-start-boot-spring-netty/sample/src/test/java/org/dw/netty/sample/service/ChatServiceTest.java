package org.dw.netty.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.dw.netty.api.message.BatchSendResult;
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
class ChatServiceTest {

    @Mock
    private SampleSessionService sampleSessionService;

    @InjectMocks
    private ChatService chatService;

    @Test
    void shouldDelegatePrivateMessageSendingToSessionService() {
        ChatMessage message = new ChatMessage("dw", "hello", "dw1");
        when(sampleSessionService.sendMessageToUser("dw1", message)).thenReturn(successfulDelivery("dw1"));

        SendResult result = chatService.sendPrivateMessage(message).toCompletableFuture().join();

        assertThat(result.successful()).isTrue();
        verify(sampleSessionService).sendMessageToUser("dw1", message);
    }

    @Test
    void shouldNotAutoCreateOnlineStateForOfflineTarget() {
        ChatMessage message = new ChatMessage("dw", "hello", "dw1");
        when(sampleSessionService.sendMessageToUser("dw1", message)).thenReturn(failedDelivery("dw1"));

        SendResult result = chatService.sendPrivateMessage(message).toCompletableFuture().join();

        assertThat(result.successful()).isFalse();
        verify(sampleSessionService).sendMessageToUser("dw1", message);
        verify(sampleSessionService, never()).isUserOnline("dw1");
    }

    @Test
    void shouldBroadcastMessageToOtherOnlineUsersOnly() {
        ChatMessage message = new ChatMessage("dw", "hello");
        when(sampleSessionService.getOnlineUsers()).thenReturn(List.of("dw", "dw1", "dw2"));
        when(sampleSessionService.sendMessageToUser("dw1", message)).thenReturn(successfulDelivery("dw1"));
        when(sampleSessionService.sendMessageToUser("dw2", message)).thenReturn(successfulDelivery("dw2"));

        BatchSendResult result = chatService.broadcastMessage(message).toCompletableFuture().join();

        assertThat(result.attemptedCount()).isEqualTo(2);
        assertThat(result.succeededCount()).isEqualTo(2);
        verify(sampleSessionService, never()).sendMessageToUser("dw", message);
        verify(sampleSessionService).sendMessageToUser("dw1", message);
        verify(sampleSessionService).sendMessageToUser("dw2", message);
    }

    private CompletableFuture<SendResult> successfulDelivery(String target) {
        return CompletableFuture.completedFuture(SendResult.succeeded(target, SendTargetType.ALIAS, SendRoute.LOCAL));
    }

    private CompletableFuture<SendResult> failedDelivery(String target) {
        return CompletableFuture.completedFuture(
                SendResult.failed(target, SendTargetType.ALIAS, SendRoute.NONE, SendStatus.TARGET_NOT_FOUND, "用户不在线"));
    }

}
