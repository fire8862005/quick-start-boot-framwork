package org.dw.netty.core.transport;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.dw.netty.common.handle.ThrottleHandler;
import org.dw.netty.common.handle.in.HealthCheckHandler;
import org.dw.netty.common.handle.in.IdleStateEventHandler;
import org.dw.netty.common.handle.in.InboundLoggingHandler;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.DuplexMetricsHandler;
import org.dw.netty.core.handle.in.SimpleConnectionIdHandler;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import io.netty.buffer.UnpooledByteBufAllocator;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslHandler;
import io.netty.handler.timeout.IdleStateHandler;

class TransportChannelConfiguratorTest {

    @Test
    void shouldConfigureTransportHandlersInStableOrder() {
        NettyProperties properties = new NettyProperties();
        properties.setUseTls(true);
        properties.setHealthCheckEnabled(true);
        properties.getLogging().setEnabled(true);
        properties.getMetrics().setEnabled(true);
        properties.getThrottle().setEnabled(true);
        properties.getIdleTime().setReader(30);

        SslContext sslContext = mock(SslContext.class);
        SslHandler sslHandler = mock(SslHandler.class);
        SimpleConnectionIdHandler connectionIdHandler = mock(SimpleConnectionIdHandler.class);
        InboundLoggingHandler inboundLoggingHandler = mock(InboundLoggingHandler.class);
        DuplexMetricsHandler duplexMetricsHandler = mock(DuplexMetricsHandler.class);
        HealthCheckHandler healthCheckHandler = mock(HealthCheckHandler.class);
        ThrottleHandler throttleHandler = mock(ThrottleHandler.class);
        IdleStateEventHandler idleStateEventHandler = mock(IdleStateEventHandler.class);
        SocketChannel channel = mock(SocketChannel.class);
        ChannelPipeline pipeline = mock(ChannelPipeline.class);

        when(channel.pipeline()).thenReturn(pipeline);
        when(channel.alloc()).thenReturn(UnpooledByteBufAllocator.DEFAULT);
        when(sslContext.newHandler(any())).thenReturn(sslHandler);
        when(pipeline.addLast(anyString(), any(ChannelHandler.class))).thenReturn(pipeline);

        TransportChannelConfigurator configurator = new TransportChannelConfigurator(
                properties,
                sslContext,
                connectionIdHandler,
                inboundLoggingHandler,
                duplexMetricsHandler,
                healthCheckHandler,
                throttleHandler,
                idleStateEventHandler);

        configurator.configure(channel);

        InOrder inOrder = inOrder(pipeline);
        inOrder.verify(pipeline).addLast("ssl", sslHandler);
        inOrder.verify(pipeline).addLast("connectionId", connectionIdHandler);
        inOrder.verify(pipeline).addLast("throttle", throttleHandler);
        inOrder.verify(pipeline).addLast("inboundLogging", inboundLoggingHandler);
        inOrder.verify(pipeline).addLast("inboundMetrics", duplexMetricsHandler);
        inOrder.verify(pipeline).addLast("httpHealthCheck", healthCheckHandler);
        inOrder.verify(pipeline).addLast(eq("idleStateHandler"), any(IdleStateHandler.class));
        inOrder.verify(pipeline).addLast("idleEventHandler", idleStateEventHandler);
    }

    @Test
    void shouldThrowWhenTlsEnabledButSslContextMissing() {
        NettyProperties properties = new NettyProperties();
        properties.setUseTls(true);

        SocketChannel channel = mock(SocketChannel.class);

        TransportChannelConfigurator configurator = new TransportChannelConfigurator(
                properties,
                null,
                mock(SimpleConnectionIdHandler.class),
                null,
                null,
                null,
                null,
                mock(IdleStateEventHandler.class));

        assertThatThrownBy(() -> configurator.configure(channel))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SslContext");
    }

    @Test
    void shouldSkipOptionalHandlersWhenDisabled() {
        NettyProperties properties = new NettyProperties();
        properties.setUseTls(false);
        properties.setHealthCheckEnabled(false);
        properties.getLogging().setEnabled(false);
        properties.getMetrics().setEnabled(false);
        properties.getThrottle().setEnabled(false);
        properties.getIdleTime().setReader(0);
        properties.getIdleTime().setWriter(0);
        properties.getIdleTime().setAll(0);

        SimpleConnectionIdHandler connectionIdHandler = mock(SimpleConnectionIdHandler.class);
        SocketChannel channel = mock(SocketChannel.class);
        ChannelPipeline pipeline = mock(ChannelPipeline.class);
        when(channel.pipeline()).thenReturn(pipeline);
        when(pipeline.addLast(anyString(), any(ChannelHandler.class))).thenReturn(pipeline);

        TransportChannelConfigurator configurator = new TransportChannelConfigurator(
                properties,
                null,
                connectionIdHandler,
                null,
                null,
                null,
                null,
                mock(IdleStateEventHandler.class));

        configurator.configure(channel);

        verify(pipeline).addLast("connectionId", connectionIdHandler);
        verify(pipeline, never()).addLast(eq("ssl"), any(ChannelHandler.class));
        verify(pipeline, never()).addLast(eq("throttle"), any(ChannelHandler.class));
        verify(pipeline, never()).addLast(eq("inboundLogging"), any(ChannelHandler.class));
        verify(pipeline, never()).addLast(eq("inboundMetrics"), any(ChannelHandler.class));
        verify(pipeline, never()).addLast(eq("httpHealthCheck"), any(ChannelHandler.class));
        verify(pipeline, never()).addLast(eq("idleStateHandler"), any(ChannelHandler.class));
        verify(pipeline, never()).addLast(eq("idleEventHandler"), any(ChannelHandler.class));
    }
}
