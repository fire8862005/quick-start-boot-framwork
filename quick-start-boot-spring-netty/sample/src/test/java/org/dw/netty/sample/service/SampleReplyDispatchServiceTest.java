package org.dw.netty.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import java.util.concurrent.CompletableFuture;

import org.dw.netty.api.context.MessageContext;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.api.message.SendRoute;
import org.dw.netty.api.message.SendTargetType;
import org.dw.netty.sample.message.ResponseMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SampleReplyDispatchServiceTest {

    @Mock
    private SampleSessionService sampleSessionService;

    @Mock
    private MessageContext messageContext;

    @InjectMocks
    private SampleReplyDispatchService sampleReplyDispatchService;

    @Test
    void shouldDispatchByUsernameAlias() {
        ResponseMessage responseMessage = ResponseMessage.success(java.util.Map.of("ok", true));
        CompletableFuture<SendResult> delivery = CompletableFuture
            .completedFuture(SendResult.succeeded("dw", SendTargetType.ALIAS, SendRoute.LOCAL));
        org.mockito.Mockito.when(sampleSessionService.sendMessageToUser("dw", responseMessage)).thenReturn(delivery);

        assertThat(sampleReplyDispatchService.dispatch(messageContext,
                SampleReplyPlan.usernameAlias("dw", responseMessage)))
            .isSameAs(delivery);

        verify(sampleSessionService).sendMessageToUser("dw", responseMessage);
    }

    @Test
    void shouldDispatchByClientAlias() {
        ResponseMessage responseMessage = ResponseMessage.success(java.util.Map.of("ok", true));
        CompletableFuture<SendResult> delivery = CompletableFuture
            .completedFuture(SendResult.succeeded("client-1", SendTargetType.ALIAS, SendRoute.LOCAL));
        org.mockito.Mockito.when(sampleSessionService.sendMessageToClient("client-1", responseMessage))
            .thenReturn(delivery);

        assertThat(sampleReplyDispatchService.dispatch(messageContext,
                SampleReplyPlan.clientAlias("client-1", responseMessage)))
            .isSameAs(delivery);

        verify(sampleSessionService).sendMessageToClient("client-1", responseMessage);
    }

    @Test
    void shouldFallbackToCurrentConnectionDispatch() {
        ResponseMessage responseMessage = ResponseMessage.success(java.util.Map.of("ok", true));
        CompletableFuture<SendResult> delivery = CompletableFuture
            .completedFuture(SendResult.succeeded("conn-1", SendTargetType.CONNECTION, SendRoute.LOCAL));
        org.mockito.Mockito.when(messageContext.reply(responseMessage)).thenReturn(delivery);

        assertThat(
                sampleReplyDispatchService.dispatch(messageContext, SampleReplyPlan.currentConnection(responseMessage)))
            .isSameAs(delivery);

        verify(messageContext).reply(responseMessage);
    }

}
