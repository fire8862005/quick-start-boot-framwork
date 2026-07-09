package org.dw.netty.core.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.netty.common.support.NettyProperties;
import org.junit.jupiter.api.Test;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;

class NettyServerTest {

    @Test
    void shouldThrowWhenBindFails() {
        NettyProperties properties = new NettyProperties();
        ServerBootstrap bootstrap = mock(ServerBootstrap.class);
        when(bootstrap.bind(any(InetSocketAddress.class))).thenThrow(new IllegalStateException("bind failed"));
        NettyServer server = new NettyServer(properties, bootstrap);

        assertThatThrownBy(server::start)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Netty服务器启动失败")
                .hasRootCauseMessage("bind failed");
        assertThat(server.isRunning()).isFalse();
    }

    @Test
    void shouldAlwaysInvokeStopCallback() {
        NettyServer server = new NettyServer(new NettyProperties(), mock(ServerBootstrap.class));
        AtomicBoolean callbackInvoked = new AtomicBoolean(false);

        server.stop(() -> callbackInvoked.set(true));

        assertThat(callbackInvoked).isTrue();
    }

    @Test
    void shouldCloseOnlyServerChannelOnStop() throws Exception {
        NettyProperties properties = new NettyProperties();
        ServerBootstrap bootstrap = mock(ServerBootstrap.class);
        ChannelFuture bindFuture = mock(ChannelFuture.class);
        ChannelFuture closeFuture = mock(ChannelFuture.class);
        Channel serverChannel = mock(Channel.class);

        when(bootstrap.bind(any(InetSocketAddress.class))).thenReturn(bindFuture);
        when(bindFuture.sync()).thenReturn(bindFuture);
        when(bindFuture.channel()).thenReturn(serverChannel);
        when(serverChannel.closeFuture()).thenReturn(closeFuture);
        when(serverChannel.close()).thenReturn(closeFuture);
        when(closeFuture.sync()).thenReturn(closeFuture);

        NettyServer server = new NettyServer(properties, bootstrap);
        server.start();
        server.stop();

        verify(serverChannel).close();
        assertThat(server.isRunning()).isFalse();
    }
}
