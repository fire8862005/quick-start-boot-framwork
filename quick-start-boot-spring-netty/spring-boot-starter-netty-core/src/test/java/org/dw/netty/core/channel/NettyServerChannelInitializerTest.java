package org.dw.netty.core.channel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.handle.out.OutboundExceptionHandler;
import org.dw.netty.common.handle.out.OutboundLoggingHandler;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistry;
import org.dw.netty.core.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.handle.in.GlobalExceptionHandler;
import org.dw.netty.core.handle.in.MessageDispatchPreparationHandler;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.protocol.defaults.AbstractStringProtocolDefinition;
import org.dw.netty.core.transport.TransportChannelConfigurator;
import org.junit.jupiter.api.Test;

import io.netty.channel.ChannelId;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.util.Attribute;
import io.netty.util.concurrent.EventExecutorGroup;

class NettyServerChannelInitializerTest {

    @Test
    void shouldFailFastWhenConfiguredProtocolIsReservedOnly() {
        NettyProperties properties = new NettyProperties();
        properties.setProtocol(ProtocolNames.CUSTOM);

        ProtocolDefinitionRegistry registry = new ProtocolDefinitionRegistry();
        ProtocolRuntimeContext runtimeContext = mock(ProtocolRuntimeContext.class);
        when(runtimeContext.businessGroup()).thenReturn(mock(EventExecutorGroup.class));
        when(runtimeContext.messageDispatchPreparationHandler()).thenReturn(mock(MessageDispatchPreparationHandler.class));
        when(runtimeContext.messageDispatcherHandler()).thenReturn(mock(MessageDispatcherHandler.class));
        when(runtimeContext.globalExceptionHandler()).thenReturn(mock(GlobalExceptionHandler.class));
        when(runtimeContext.outboundLoggingHandler()).thenReturn(mock(OutboundLoggingHandler.class));
        when(runtimeContext.outboundExceptionHandler()).thenReturn(mock(OutboundExceptionHandler.class));
        TransportChannelConfigurator transportChannelConfigurator = mock(TransportChannelConfigurator.class);
        SocketChannel channel = mockChannel();

        NettyServerChannelInitializer initializer = new NettyServerChannelInitializer(
                registry,
                runtimeContext,
                properties,
                transportChannelConfigurator);

        assertThatThrownBy(() -> initializer.initChannel(channel))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("reserved only");

        verify(transportChannelConfigurator).configure(channel);
    }

    @Test
    void shouldFailFastWhenStaticProtocolDefinitionIsMissing() {
        NettyProperties properties = new NettyProperties();
        properties.setProtocol(ProtocolNames.JSON);

        ProtocolDefinitionRegistry registry = new ProtocolDefinitionRegistry();
        ProtocolRuntimeContext runtimeContext = mock(ProtocolRuntimeContext.class);
        when(runtimeContext.businessGroup()).thenReturn(mock(EventExecutorGroup.class));
        when(runtimeContext.messageDispatchPreparationHandler()).thenReturn(mock(MessageDispatchPreparationHandler.class));
        when(runtimeContext.messageDispatcherHandler()).thenReturn(mock(MessageDispatcherHandler.class));
        when(runtimeContext.globalExceptionHandler()).thenReturn(mock(GlobalExceptionHandler.class));
        when(runtimeContext.outboundLoggingHandler()).thenReturn(mock(OutboundLoggingHandler.class));
        when(runtimeContext.outboundExceptionHandler()).thenReturn(mock(OutboundExceptionHandler.class));
        TransportChannelConfigurator transportChannelConfigurator = mock(TransportChannelConfigurator.class);
        SocketChannel channel = mockChannel();

        NettyServerChannelInitializer initializer = new NettyServerChannelInitializer(
                registry,
                runtimeContext,
                properties,
                transportChannelConfigurator);

        assertThatThrownBy(() -> initializer.initChannel(channel))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No protocol definition found");

        verify(transportChannelConfigurator).configure(channel);
    }

    @Test
    void shouldConfigureStaticProtocolWhenDefinitionExists() throws Exception {
        NettyProperties properties = new NettyProperties();
        properties.setProtocol(ProtocolNames.STRING);

        AtomicBoolean configured = new AtomicBoolean(false);
        AbstractStringProtocolDefinition definition = new AbstractStringProtocolDefinition() {
            @Override
            protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
            }

            @Override
            protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                configured.set(true);
            }
        };
        ProtocolDefinitionRegistry registry = new ProtocolDefinitionRegistry();
        registry.registerDefinition(definition);

        ProtocolRuntimeContext runtimeContext = mock(ProtocolRuntimeContext.class);
        when(runtimeContext.businessGroup()).thenReturn(mock(EventExecutorGroup.class));
        when(runtimeContext.messageDispatchPreparationHandler()).thenReturn(mock(MessageDispatchPreparationHandler.class));
        when(runtimeContext.messageDispatcherHandler()).thenReturn(mock(MessageDispatcherHandler.class));
        when(runtimeContext.globalExceptionHandler()).thenReturn(mock(GlobalExceptionHandler.class));
        when(runtimeContext.outboundLoggingHandler()).thenReturn(mock(OutboundLoggingHandler.class));
        when(runtimeContext.outboundExceptionHandler()).thenReturn(mock(OutboundExceptionHandler.class));
        TransportChannelConfigurator transportChannelConfigurator = mock(TransportChannelConfigurator.class);
        SocketChannel channel = mockChannel();
        when(channel.pipeline()).thenReturn(mock(ChannelPipeline.class));

        NettyServerChannelInitializer initializer = new NettyServerChannelInitializer(
                registry,
                runtimeContext,
                properties,
                transportChannelConfigurator);

        initializer.initChannel(channel);

        verify(transportChannelConfigurator).configure(channel);
        assertThat(configured.get()).isTrue();
    }

    private SocketChannel mockChannel() {
        SocketChannel channel = mock(SocketChannel.class);
        ChannelId channelId = mock(ChannelId.class);
        @SuppressWarnings("unchecked")
        Attribute<String> protocolAttribute = mock(Attribute.class);
        when(channel.id()).thenReturn(channelId);
        when(channel.attr(ChannelAttributes.PROTOCOL_TYPE)).thenReturn(protocolAttribute);
        when(channelId.asShortText()).thenReturn("test-channel");
        return channel;
    }
}
