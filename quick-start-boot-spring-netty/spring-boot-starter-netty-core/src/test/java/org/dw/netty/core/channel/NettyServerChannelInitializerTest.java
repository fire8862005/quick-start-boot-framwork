package org.dw.netty.core.channel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.netty.api.constant.ChannelAttributes;
import org.dw.netty.api.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.protocol.ActiveProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractStringProtocolDefinition;
import org.dw.netty.core.transport.TransportChannelConfigurator;
import org.junit.jupiter.api.Test;

import io.netty.channel.ChannelId;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.util.Attribute;

class NettyServerChannelInitializerTest {

    @Test
    void shouldConfigureTransportBeforeActiveProtocol() throws Exception {
        AtomicBoolean configured = new AtomicBoolean(false);
        AbstractStringProtocolDefinition definition = new AbstractStringProtocolDefinition() {
            @Override
            protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline,
                    ProtocolRuntimeContext context) {
            }

            @Override
            protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline,
                    ProtocolRuntimeContext context) {
                configured.set(true);
            }
        };
        ActiveProtocolDefinition active = new ActiveProtocolDefinition("string", List.of(definition));
        ProtocolRuntimeContext runtimeContext = mock(ProtocolRuntimeContext.class);
        TransportChannelConfigurator transport = mock(TransportChannelConfigurator.class);
        SocketChannel channel = mockChannel();
        when(channel.pipeline()).thenReturn(mock(ChannelPipeline.class));

        new NettyServerChannelInitializer(active, runtimeContext, transport).initChannel(channel);

        verify(transport).configure(channel);
        assertThat(configured).isTrue();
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
