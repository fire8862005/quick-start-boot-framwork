package org.dw.netty.core.management;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;

import org.dw.netty.common.message.StringMessage;
import org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder;
import org.junit.jupiter.api.Test;

import io.netty.channel.Channel;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * 默认连接服务测试。
 */
class DefaultConnectionServiceTest {

    @Test
    void shouldRollbackLocalRegistrationWhenDirectoryRegistrationFails() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        ConnectionDirectory connectionDirectory = mock(ConnectionDirectory.class);
        CrossNodeMessageRouter crossNodeMessageRouter = mock(CrossNodeMessageRouter.class);
        Channel channel = mock(Channel.class);
        when(localChannelRegistry.registerConnection("conn-1", channel)).thenReturn(true);
        when(channel.remoteAddress()).thenReturn(new InetSocketAddress("127.0.0.1", 9000));
        when(connectionDirectory.registerConnection("conn-1", "node-a", "/127.0.0.1:9000")).thenReturn(false);

        DefaultConnectionService connectionService = new DefaultConnectionService(
                "node-a",
                localChannelRegistry,
                connectionDirectory,
                crossNodeMessageRouter);

        boolean registered = connectionService.registerConnection("conn-1", channel);

        assertThat(registered).isFalse();
        verify(localChannelRegistry).unregisterConnection("conn-1");
    }

    @Test
    void shouldSendMessageThroughActiveLocalChannel() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        ConnectionDirectory connectionDirectory = mock(ConnectionDirectory.class);
        CrossNodeMessageRouter crossNodeMessageRouter = mock(CrossNodeMessageRouter.class);
        Channel channel = mock(Channel.class);
        StringMessage message = new StringMessage("hello");
        when(localChannelRegistry.getChannel("conn-1")).thenReturn(channel);
        when(channel.isActive()).thenReturn(true);

        DefaultConnectionService connectionService = new DefaultConnectionService(
                "node-a",
                localChannelRegistry,
                connectionDirectory,
                crossNodeMessageRouter);

        boolean sent = connectionService.sendMessage("conn-1", message);

        assertThat(sent).isTrue();
        verify(channel).writeAndFlush(message);
        verify(connectionDirectory, never()).getNodeId("conn-1");
    }

    @Test
    void shouldRouteMessageToRemoteNodeWhenConnectionIsNotLocal() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        ConnectionDirectory connectionDirectory = mock(ConnectionDirectory.class);
        CrossNodeMessageRouter crossNodeMessageRouter = mock(CrossNodeMessageRouter.class);
        StringMessage message = new StringMessage("hello");
        when(localChannelRegistry.getChannel("conn-2")).thenReturn(null);
        when(connectionDirectory.getNodeId("conn-2")).thenReturn("node-b");
        when(crossNodeMessageRouter.sendToRemote("conn-2", "node-b", message)).thenReturn(true);

        DefaultConnectionService connectionService = new DefaultConnectionService(
                "node-a",
                localChannelRegistry,
                connectionDirectory,
                crossNodeMessageRouter);

        boolean sent = connectionService.sendMessage("conn-2", message);

        assertThat(sent).isTrue();
        verify(crossNodeMessageRouter).sendToRemote("conn-2", "node-b", message);
    }

    @Test
    void shouldBroadcastToLocalChannelsAndRemoteNodes() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        ConnectionDirectory connectionDirectory = mock(ConnectionDirectory.class);
        CrossNodeMessageRouter crossNodeMessageRouter = mock(CrossNodeMessageRouter.class);
        Channel activeChannel = mock(Channel.class);
        Channel inactiveChannel = mock(Channel.class);
        StringMessage message = new StringMessage("broadcast");
        when(localChannelRegistry.getChannels()).thenReturn(List.of(activeChannel, inactiveChannel));
        when(activeChannel.isActive()).thenReturn(true);
        when(inactiveChannel.isActive()).thenReturn(false);
        when(connectionDirectory.getAllNodeIds()).thenReturn(List.of("node-a", "node-b", "node-b", "node-c"));
        when(crossNodeMessageRouter.broadcastToRemote(List.of("node-b", "node-c"), message)).thenReturn(2);

        DefaultConnectionService connectionService = new DefaultConnectionService(
                "node-a",
                localChannelRegistry,
                connectionDirectory,
                crossNodeMessageRouter);

        int deliveredCount = connectionService.broadcast(message);

        assertThat(deliveredCount).isEqualTo(3);
        verify(activeChannel).writeAndFlush(message);
        verify(crossNodeMessageRouter).broadcastToRemote(List.of("node-b", "node-c"), message);
    }

    @Test
    void shouldBuildConnectionStatisticsWithDirectoryFallback() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        ConnectionDirectory connectionDirectory = mock(ConnectionDirectory.class);
        CrossNodeMessageRouter crossNodeMessageRouter = mock(CrossNodeMessageRouter.class);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        when(localChannelRegistry.size()).thenReturn(2);
        when(localChannelRegistry.countActiveChannels()).thenReturn(1L);
        when(localChannelRegistry.getConnectionIds()).thenReturn(List.of("conn-1", "conn-2"));
        when(connectionDirectory.getAllConnectionIds()).thenThrow(new IllegalStateException("目录不可用"));
        when(connectionDirectory.getAllNodeIds()).thenReturn(List.of("node-a", "node-b"));

        DefaultConnectionService connectionService = new DefaultConnectionService(
                "node-a",
                localChannelRegistry,
                connectionDirectory,
                crossNodeMessageRouter,
                new NettyRuntimeMetricsRecorder(meterRegistry));

        Map<String, Object> statistics = connectionService.getConnectionStatistics();

        assertThat(statistics).containsEntry("nodeId", "node-a");
        assertThat(statistics).containsEntry("localConnections", 2);
        assertThat(statistics).containsEntry("activeConnections", 1L);
        assertThat(statistics).containsEntry("totalConnections", 2);
        assertThat(statistics).containsEntry("totalNodes", 2);
        assertThat(statistics).containsEntry("connectionIds", List.of("conn-1", "conn-2"));
        assertThat(meterRegistry.get("netty.connection.route.failures.total")
                .tag("action", "directory_fallback")
                .counter()
                .count()).isEqualTo(1.0);
    }

    @Test
    void shouldRecordRouteFailureWhenRemoteSendReturnsFalse() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        ConnectionDirectory connectionDirectory = mock(ConnectionDirectory.class);
        CrossNodeMessageRouter crossNodeMessageRouter = mock(CrossNodeMessageRouter.class);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        StringMessage message = new StringMessage("hello");
        when(localChannelRegistry.getChannel("conn-2")).thenReturn(null);
        when(connectionDirectory.getNodeId("conn-2")).thenReturn("node-b");
        when(crossNodeMessageRouter.sendToRemote("conn-2", "node-b", message)).thenReturn(false);

        DefaultConnectionService connectionService = new DefaultConnectionService(
                "node-a",
                localChannelRegistry,
                connectionDirectory,
                crossNodeMessageRouter,
                new NettyRuntimeMetricsRecorder(meterRegistry));

        boolean sent = connectionService.sendMessage("conn-2", message);

        assertThat(sent).isFalse();
        assertThat(meterRegistry.get("netty.connection.route.failures.total")
                .tag("action", "remote_send_failed")
                .counter()
                .count()).isEqualTo(1.0);
    }

    @Test
    void shouldRecordRouteFailureWhenConnectionCannotBeResolved() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        ConnectionDirectory connectionDirectory = mock(ConnectionDirectory.class);
        CrossNodeMessageRouter crossNodeMessageRouter = mock(CrossNodeMessageRouter.class);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        StringMessage message = new StringMessage("hello");
        when(localChannelRegistry.getChannel("conn-3")).thenReturn(null);
        when(connectionDirectory.getNodeId("conn-3")).thenReturn(null);

        DefaultConnectionService connectionService = new DefaultConnectionService(
                "node-a",
                localChannelRegistry,
                connectionDirectory,
                crossNodeMessageRouter,
                new NettyRuntimeMetricsRecorder(meterRegistry));

        boolean sent = connectionService.sendMessage("conn-3", message);

        assertThat(sent).isFalse();
        assertThat(meterRegistry.get("netty.connection.route.failures.total")
                .tag("action", "connection_not_found")
                .counter()
                .count()).isEqualTo(1.0);
    }
}
