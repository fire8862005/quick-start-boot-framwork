package org.dw.netty.sample.service;

import static org.mockito.Mockito.verify;

import org.dw.netty.sample.message.ResponseMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import io.netty.channel.ChannelHandlerContext;

@ExtendWith(MockitoExtension.class)
class SampleReplyDispatchServiceTest {

    @Mock
    private SampleSessionService sampleSessionService;

    @Mock
    private ChannelHandlerContext channelHandlerContext;

    @InjectMocks
    private SampleReplyDispatchService sampleReplyDispatchService;

    @Test
    void shouldDispatchByUsernameAlias() {
        ResponseMessage responseMessage = ResponseMessage.success(java.util.Map.of("ok", true));

        sampleReplyDispatchService.dispatch(
                channelHandlerContext,
                SampleReplyPlan.usernameAlias("dw", responseMessage));

        verify(sampleSessionService).sendMessageToUser("dw", responseMessage);
    }

    @Test
    void shouldDispatchByClientAlias() {
        ResponseMessage responseMessage = ResponseMessage.success(java.util.Map.of("ok", true));

        sampleReplyDispatchService.dispatch(
                channelHandlerContext,
                SampleReplyPlan.clientAlias("client-1", responseMessage));

        verify(sampleSessionService).sendMessageToClient("client-1", responseMessage);
    }

    @Test
    void shouldFallbackToCurrentConnectionDispatch() {
        ResponseMessage responseMessage = ResponseMessage.success(java.util.Map.of("ok", true));

        sampleReplyDispatchService.dispatch(
                channelHandlerContext,
                SampleReplyPlan.currentConnection(responseMessage));

        verify(channelHandlerContext).writeAndFlush(responseMessage);
    }
}
