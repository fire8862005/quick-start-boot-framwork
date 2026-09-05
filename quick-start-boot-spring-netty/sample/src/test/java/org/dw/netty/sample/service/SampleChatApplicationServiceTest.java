package org.dw.netty.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.CompletableFuture;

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
class SampleChatApplicationServiceTest {

    @Mock
    private ChatService chatService;

    @Mock
    private SampleSessionService sampleSessionService;

    @InjectMocks
    private SampleChatApplicationService sampleChatApplicationService;

    @Test
    void shouldSendPrivateMessageAndReplyByUsernameAlias() {
        ChatMessage message = new ChatMessage("dw", "hello", "dw1");
        when(sampleSessionService.isUserOnline("dw")).thenReturn(true);
        when(chatService.sendPrivateMessage(message)).thenReturn(successfulDelivery("dw1"));

        SampleReplyPlan replyPlan = sampleChatApplicationService.handleInboundMessage(message)
            .toCompletableFuture()
            .join();

        assertThat(replyPlan.getRouteType()).isEqualTo(SampleReplyPlan.RouteType.USERNAME_ALIAS);
        assertThat(replyPlan.getTarget()).isEqualTo("dw");
        assertThat(replyPlan.getResponseMessage().isSuccess()).isTrue();
        verify(chatService).sendPrivateMessage(message);
    }

    @Test
    void shouldReplyToCurrentConnectionWhenSenderOffline() {
        ChatMessage message = new ChatMessage("dw", "hello");
        when(sampleSessionService.isUserOnline("dw")).thenReturn(false);

        SampleReplyPlan replyPlan = sampleChatApplicationService.handleInboundMessage(message)
            .toCompletableFuture()
            .join();

        assertThat(replyPlan.getRouteType()).isEqualTo(SampleReplyPlan.RouteType.CURRENT_CONNECTION);
        assertThat(replyPlan.getResponseMessage().isSuccess()).isFalse();
        assertThat(replyPlan.getResponseMessage().getMessage()).isEqualTo("参数错误: 用户不在线");
    }

    @Test
    void shouldReplyByUsernameAliasWhenPrivateTargetOffline() {
        ChatMessage message = new ChatMessage("dw", "hello", "dw1");
        when(sampleSessionService.isUserOnline("dw")).thenReturn(true);
        when(chatService.sendPrivateMessage(message)).thenReturn(failedDelivery("dw1"));

        SampleReplyPlan replyPlan = sampleChatApplicationService.handleInboundMessage(message)
            .toCompletableFuture()
            .join();

        assertThat(replyPlan.getRouteType()).isEqualTo(SampleReplyPlan.RouteType.USERNAME_ALIAS);
        assertThat(replyPlan.getTarget()).isEqualTo("dw");
        assertThat(replyPlan.getResponseMessage().isSuccess()).isFalse();
        assertThat(replyPlan.getResponseMessage().getMessage()).isEqualTo("参数错误: 目标用户不在线");
    }

    private CompletableFuture<SendResult> successfulDelivery(String target) {
        return CompletableFuture.completedFuture(SendResult.succeeded(target, SendTargetType.ALIAS, SendRoute.LOCAL));
    }

    private CompletableFuture<SendResult> failedDelivery(String target) {
        return CompletableFuture.completedFuture(
                SendResult.failed(target, SendTargetType.ALIAS, SendRoute.NONE, SendStatus.TARGET_NOT_FOUND, "用户不在线"));
    }

}
