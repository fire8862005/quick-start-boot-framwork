package org.dw.netty.core.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.netty.api.constant.ChannelAttributes;
import org.dw.netty.api.context.MessageContext;
import org.dw.netty.api.inbound.InboundInterceptorFailurePolicy;
import org.dw.netty.api.message.AbstractMessage;
import org.dw.netty.api.processor.CommandProcessor;
import org.dw.netty.api.processor.RequestProcessor;
import org.junit.jupiter.api.Test;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.Attribute;

class MessageDispatchServiceTest {

    @Test
    void shouldDispatchCommandProcessorWithoutWritingResponse() {
        MessageProcessorRegistry registry = new MessageProcessorRegistry();
        TrackingCommandProcessor processor = new TrackingCommandProcessor();
        registry.register(processor);

        MessageDispatchService dispatchService = new MessageDispatchService(registry);
        ChannelHandlerContext ctx = mockContext();

        boolean handled = dispatchService.dispatch(ctx, new CommandMessage());

        assertThat(handled).isTrue();
        assertThat(processor.invoked).isTrue();
    }

    @Test
    void shouldDispatchRequestProcessorAndWriteResponse() {
        MessageProcessorRegistry registry = new MessageProcessorRegistry();
        ReplyingRequestProcessor processor = new ReplyingRequestProcessor();
        registry.register(processor);

        MessageDispatchService dispatchService = new MessageDispatchService(registry);
        ChannelHandlerContext ctx = mockContext();
        ResponseMessage response = new ResponseMessage();
        processor.response = response;

        boolean handled = dispatchService.dispatch(ctx, new RequestMessage());

        assertThat(handled).isTrue();
        assertThat(processor.invoked).isTrue();
        verify(ctx.channel()).writeAndFlush(org.mockito.ArgumentMatchers.eq(response),
                org.mockito.ArgumentMatchers.any(io.netty.channel.ChannelPromise.class));
    }

    @Test
    void shouldReturnFalseWhenNoProcessorRegistered() {
        MessageDispatchService dispatchService = new MessageDispatchService(new MessageProcessorRegistry());

        boolean handled = dispatchService.dispatch(mockContext(), new CommandMessage());

        assertThat(handled).isFalse();
    }

    @Test
    void shouldFireExceptionCaughtWhenProcessorThrows() {
        MessageProcessorRegistry registry = new MessageProcessorRegistry();
        FailingCommandProcessor processor = new FailingCommandProcessor();
        registry.register(processor);

        MessageDispatchService dispatchService = new MessageDispatchService(registry);
        ChannelHandlerContext ctx = mockContext();

        boolean handled = dispatchService.dispatch(ctx, new CommandMessage());

        assertThat(handled).isTrue();
        verify(ctx, times(1)).fireExceptionCaught(processor.exception);
    }

    @Test
    void shouldDispatchReplacedMessageAfterInboundInterception() {
        MessageProcessorRegistry registry = new MessageProcessorRegistry();
        ReplacementCommandProcessor processor = new ReplacementCommandProcessor();
        registry.register(processor);

        InboundMessageInterceptorRegistry interceptorRegistry = new InboundMessageInterceptorRegistry();
        interceptorRegistry.register(new InboundMessageInterceptorDelegate() {
            @Override
            public String name() {
                return "replaceCommand";
            }

            @Override
            public Class<? extends org.dw.netty.api.message.Message> messageType() {
                return CommandMessage.class;
            }

            @Override
            public boolean supports(MessageContext context, org.dw.netty.api.message.Message message) {
                return true;
            }

            @Override
            public org.dw.netty.api.message.Message intercept(MessageContext context,
                    org.dw.netty.api.message.Message message) {
                return new ReplacementMessage();
            }

            @Override
            public InboundInterceptorFailurePolicy failurePolicy() {
                return InboundInterceptorFailurePolicy.BLOCK;
            }

            @Override
            public int getOrder() {
                return 0;
            }
        });

        MessageDispatchService dispatchService = new MessageDispatchService(registry,
                new InboundMessageInterceptionService(interceptorRegistry));

        boolean handled = dispatchService.dispatch(mockContext(), new CommandMessage());

        assertThat(handled).isTrue();
        assertThat(processor.invoked.get()).isTrue();
    }

    @Test
    void shouldFireExceptionCaughtWhenBlockingInboundInterceptorFails() {
        MessageProcessorRegistry registry = new MessageProcessorRegistry();
        TrackingCommandProcessor processor = new TrackingCommandProcessor();
        registry.register(processor);

        InboundMessageInterceptorRegistry interceptorRegistry = new InboundMessageInterceptorRegistry();
        interceptorRegistry.register(new InboundMessageInterceptorDelegate() {
            @Override
            public String name() {
                return "blockingInterceptor";
            }

            @Override
            public Class<? extends org.dw.netty.api.message.Message> messageType() {
                return CommandMessage.class;
            }

            @Override
            public boolean supports(MessageContext context, org.dw.netty.api.message.Message message) {
                return true;
            }

            @Override
            public org.dw.netty.api.message.Message intercept(MessageContext context,
                    org.dw.netty.api.message.Message message) {
                throw new IllegalStateException("interceptor failed");
            }

            @Override
            public InboundInterceptorFailurePolicy failurePolicy() {
                return InboundInterceptorFailurePolicy.BLOCK;
            }

            @Override
            public int getOrder() {
                return 0;
            }
        });

        MessageDispatchService dispatchService = new MessageDispatchService(registry,
                new InboundMessageInterceptionService(interceptorRegistry));
        ChannelHandlerContext ctx = mockContext();

        boolean handled = dispatchService.dispatch(ctx, new CommandMessage());

        assertThat(handled).isTrue();
        assertThat(processor.invoked).isFalse();
        verify(ctx, times(1)).fireExceptionCaught(org.mockito.ArgumentMatchers.any(IllegalStateException.class));
    }

    private static final class CommandMessage extends AbstractMessage {

    }

    private static final class RequestMessage extends AbstractMessage {

    }

    private static final class ResponseMessage extends AbstractMessage {

    }

    private static final class ReplacementMessage extends AbstractMessage {

    }

    private static final class TrackingCommandProcessor implements CommandProcessor<CommandMessage> {

        private boolean invoked;

        @Override
        public void processCommand(MessageContext context, CommandMessage command) {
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
        public ResponseMessage processRequest(MessageContext context, RequestMessage request) {
            this.invoked = true;
            return response;
        }

        @Override
        public Class<RequestMessage> getMessageType() {
            return RequestMessage.class;
        }

    }

    private static final class ReplacementCommandProcessor implements CommandProcessor<ReplacementMessage> {

        private final AtomicBoolean invoked = new AtomicBoolean(false);

        @Override
        public void processCommand(MessageContext context, ReplacementMessage command) {
            invoked.set(true);
        }

        @Override
        public Class<ReplacementMessage> getMessageType() {
            return ReplacementMessage.class;
        }

    }

    private static final class FailingCommandProcessor implements CommandProcessor<CommandMessage> {

        private final IllegalStateException exception = new IllegalStateException("processor failed");

        @Override
        public void processCommand(MessageContext context, CommandMessage command) {
            throw exception;
        }

        @Override
        public Class<CommandMessage> getMessageType() {
            return CommandMessage.class;
        }

    }

    @SuppressWarnings("unchecked")
    private ChannelHandlerContext mockContext() {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        Channel channel = mock(Channel.class);
        Attribute<String> messageIdAttribute = mock(Attribute.class);
        Attribute<String> messageTypeAttribute = mock(Attribute.class);
        Attribute<String> connectionIdAttribute = mock(Attribute.class);
        Attribute<String> protocolTypeAttribute = mock(Attribute.class);
        when(ctx.channel()).thenReturn(channel);
        when(channel.attr(ChannelAttributes.CURRENT_MESSAGE_ID)).thenReturn(messageIdAttribute);
        when(channel.attr(ChannelAttributes.CURRENT_MESSAGE_TYPE)).thenReturn(messageTypeAttribute);
        when(channel.attr(ChannelAttributes.CONNECTION_ID)).thenReturn(connectionIdAttribute);
        when(channel.attr(ChannelAttributes.PROTOCOL_TYPE)).thenReturn(protocolTypeAttribute);
        when(connectionIdAttribute.get()).thenReturn("test-connection");
        when(protocolTypeAttribute.get()).thenReturn("test-protocol");
        return ctx;
    }

}
