package org.dw.netty.core.protocol;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.handle.in.GlobalExceptionHandler;
import org.dw.netty.common.handle.out.OutboundExceptionHandler;
import org.dw.netty.common.handle.out.OutboundLoggingHandler;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;
import org.junit.jupiter.api.Test;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.util.Attribute;
import io.netty.util.concurrent.DefaultEventExecutorGroup;
import io.netty.util.concurrent.EventExecutorGroup;

class AbstractProtocolPipelineConfiguratorTest {

    @Test
    void shouldMountDispatcherHandlerOnBusinessGroup() {
        MessageDispatcherHandler dispatcherHandler = mock(MessageDispatcherHandler.class);
        GlobalExceptionHandler globalExceptionHandler = mock(GlobalExceptionHandler.class);
        OutboundLoggingHandler outboundLoggingHandler = mock(OutboundLoggingHandler.class);
        OutboundExceptionHandler outboundExceptionHandler = mock(OutboundExceptionHandler.class);
        OutboundMessageInterceptorHandler outboundMessageInterceptorHandler = mock(OutboundMessageInterceptorHandler.class);
        SocketChannel channel = mock(SocketChannel.class);
        ChannelPipeline pipeline = mock(ChannelPipeline.class);
        @SuppressWarnings("unchecked")
        Attribute<String> protocolAttribute = mock(Attribute.class);
        EventExecutorGroup businessGroup = new DefaultEventExecutorGroup(1);

        try {
            when(channel.pipeline()).thenReturn(pipeline);
            when(channel.attr(ChannelAttributes.PROTOCOL_TYPE)).thenReturn(protocolAttribute);
            when(pipeline.addLast(anyString(), any(ChannelHandler.class))).thenReturn(pipeline);
            when(pipeline.addLast(any(EventExecutorGroup.class), anyString(), any(ChannelHandler.class))).thenReturn(pipeline);

            AbstractProtocolPipelineConfigurator configurator = new TestProtocolPipelineConfigurator(
                    dispatcherHandler,
                    businessGroup,
                    globalExceptionHandler,
                    outboundLoggingHandler,
                    outboundExceptionHandler,
                    outboundMessageInterceptorHandler,
                    ProtocolMessageExchangePattern.BUSINESS_MESSAGE);

            configurator.configure(channel);

            verify(pipeline).addLast(businessGroup, "dispatcherHandler", dispatcherHandler);
            verify(pipeline).addLast("globalExceptionHandler", globalExceptionHandler);
        } finally {
            businessGroup.shutdownGracefully().syncUninterruptibly();
        }
    }

    @Test
    void shouldSkipDispatcherHandlerForNativeProtocol() {
        MessageDispatcherHandler dispatcherHandler = mock(MessageDispatcherHandler.class);
        GlobalExceptionHandler globalExceptionHandler = mock(GlobalExceptionHandler.class);
        OutboundLoggingHandler outboundLoggingHandler = mock(OutboundLoggingHandler.class);
        OutboundExceptionHandler outboundExceptionHandler = mock(OutboundExceptionHandler.class);
        OutboundMessageInterceptorHandler outboundMessageInterceptorHandler = mock(OutboundMessageInterceptorHandler.class);
        SocketChannel channel = mock(SocketChannel.class);
        ChannelPipeline pipeline = mock(ChannelPipeline.class);
        @SuppressWarnings("unchecked")
        Attribute<String> protocolAttribute = mock(Attribute.class);
        EventExecutorGroup businessGroup = new DefaultEventExecutorGroup(1);

        try {
            when(channel.pipeline()).thenReturn(pipeline);
            when(channel.attr(ChannelAttributes.PROTOCOL_TYPE)).thenReturn(protocolAttribute);
            when(pipeline.addLast(anyString(), any(ChannelHandler.class))).thenReturn(pipeline);
            when(pipeline.addLast(any(EventExecutorGroup.class), anyString(), any(ChannelHandler.class))).thenReturn(pipeline);

            AbstractProtocolPipelineConfigurator configurator = new TestProtocolPipelineConfigurator(
                    dispatcherHandler,
                    businessGroup,
                    globalExceptionHandler,
                    outboundLoggingHandler,
                    outboundExceptionHandler,
                    outboundMessageInterceptorHandler,
                    ProtocolMessageExchangePattern.NATIVE);

            configurator.configure(channel);

            verify(pipeline, never()).addLast(businessGroup, "dispatcherHandler", dispatcherHandler);
            verify(pipeline).addLast("globalExceptionHandler", globalExceptionHandler);
        } finally {
            businessGroup.shutdownGracefully().syncUninterruptibly();
        }
    }

    private static final class TestProtocolPipelineConfigurator extends AbstractProtocolPipelineConfigurator {

        private final ProtocolMessageExchangePattern exchangePattern;

        private TestProtocolPipelineConfigurator(
                MessageDispatcherHandler dispatcherHandler,
                EventExecutorGroup businessGroup,
                GlobalExceptionHandler globalExceptionHandler,
                OutboundLoggingHandler outboundLoggingHandler,
                OutboundExceptionHandler outboundExceptionHandler,
                OutboundMessageInterceptorHandler outboundMessageInterceptorHandler,
                ProtocolMessageExchangePattern exchangePattern) {
            super(dispatcherHandler, businessGroup, globalExceptionHandler, outboundLoggingHandler,
                    outboundExceptionHandler, outboundMessageInterceptorHandler);
            this.exchangePattern = exchangePattern;
        }

        @Override
        public String getProtocolName() {
            return "test-protocol";
        }

        @Override
        public ProtocolMessageExchangePattern getMessageExchangePattern() {
            return exchangePattern;
        }

        @Override
        protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline) {
        }

        @Override
        protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline) {
        }
    }
}
