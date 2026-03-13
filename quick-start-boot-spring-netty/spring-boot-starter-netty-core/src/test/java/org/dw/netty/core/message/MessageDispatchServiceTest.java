package org.dw.netty.core.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.dw.netty.common.message.AbstractMessage;
import org.junit.jupiter.api.Test;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;

class MessageDispatchServiceTest {

    @Test
    void shouldDispatchCommandProcessorWithoutWritingResponse() {
        MessageProcessorRegistry registry = new MessageProcessorRegistry();
        TrackingCommandProcessor processor = new TrackingCommandProcessor();
        registry.register(processor);

        MessageDispatchService dispatchService = new MessageDispatchService(registry);
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);

        boolean handled = dispatchService.dispatch(ctx, new CommandMessage());

        assertThat(handled).isTrue();
        assertThat(processor.invoked).isTrue();
        verify(ctx, never()).channel();
    }

    @Test
    void shouldDispatchRequestProcessorAndWriteResponse() {
        MessageProcessorRegistry registry = new MessageProcessorRegistry();
        ReplyingRequestProcessor processor = new ReplyingRequestProcessor();
        registry.register(processor);

        MessageDispatchService dispatchService = new MessageDispatchService(registry);
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        Channel channel = mock(Channel.class);
        when(ctx.channel()).thenReturn(channel);

        ResponseMessage response = new ResponseMessage();
        processor.response = response;

        boolean handled = dispatchService.dispatch(ctx, new RequestMessage());

        assertThat(handled).isTrue();
        assertThat(processor.invoked).isTrue();
        verify(channel).writeAndFlush(response);
    }

    @Test
    void shouldReturnFalseWhenNoProcessorRegistered() {
        MessageDispatchService dispatchService = new MessageDispatchService(new MessageProcessorRegistry());

        boolean handled = dispatchService.dispatch(mock(ChannelHandlerContext.class), new CommandMessage());

        assertThat(handled).isFalse();
    }

    @Test
    void shouldFireExceptionCaughtWhenProcessorThrows() {
        MessageProcessorRegistry registry = new MessageProcessorRegistry();
        FailingCommandProcessor processor = new FailingCommandProcessor();
        registry.register(processor);

        MessageDispatchService dispatchService = new MessageDispatchService(registry);
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);

        boolean handled = dispatchService.dispatch(ctx, new CommandMessage());

        assertThat(handled).isTrue();
        verify(ctx, times(1)).fireExceptionCaught(processor.exception);
    }

    private static final class CommandMessage extends AbstractMessage {
    }

    private static final class RequestMessage extends AbstractMessage {
    }

    private static final class ResponseMessage extends AbstractMessage {
    }

    private static final class TrackingCommandProcessor implements CommandProcessor<CommandMessage> {

        private boolean invoked;

        @Override
        public void processCommand(ChannelHandlerContext ctx, CommandMessage command) {
            this.invoked = true;
        }

        @Override
        public Class<CommandMessage> getMessageType() {
            return CommandMessage.class;
        }
    }

    private static final class ReplyingRequestProcessor implements RequestProcessor<RequestMessage, ResponseMessage> {

        private boolean invoked;
        private ResponseMessage response;

        @Override
        public ResponseMessage processRequest(ChannelHandlerContext ctx, RequestMessage request) {
            this.invoked = true;
            return response;
        }

        @Override
        public Class<RequestMessage> getMessageType() {
            return RequestMessage.class;
        }
    }

    private static final class FailingCommandProcessor implements CommandProcessor<CommandMessage> {

        private final IllegalStateException exception = new IllegalStateException("processor failed");

        @Override
        public void processCommand(ChannelHandlerContext ctx, CommandMessage command) {
            throw exception;
        }

        @Override
        public Class<CommandMessage> getMessageType() {
            return CommandMessage.class;
        }
    }
}
