package org.dw.netty.core.management;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.dw.netty.api.constant.ChannelAttributes;
import org.dw.netty.api.message.BatchSendResult;
import org.dw.netty.api.message.BroadcastResult;
import org.dw.netty.api.message.ConnectionStatistics;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.api.message.SendRoute;
import org.dw.netty.api.message.SendStatus;
import org.dw.netty.api.message.SendTargetType;
import org.dw.netty.api.message.StringMessage;
import org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder;
import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;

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

        DefaultConnectionService connectionService = new DefaultConnectionService("node-a", localChannelRegistry,
                connectionDirectory, crossNodeMessageRouter);

        assertThat(connectionService.registerConnection("conn-1", channel)).isFalse();
        verify(localChannelRegistry).unregisterConnection("conn-1");
    }

    @Test
    void shouldCompleteLocalSendOnlyAfterChannelWriteSucceeds() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        ConnectionDirectory connectionDirectory = mock(ConnectionDirectory.class);
        Channel channel = successfulChannel("conn-1");
        StringMessage message = new StringMessage("hello");
        when(localChannelRegistry.getChannel("conn-1")).thenReturn(channel);

        DefaultConnectionService connectionService = new DefaultConnectionService("node-a", localChannelRegistry,
                connectionDirectory, mock(CrossNodeMessageRouter.class));

        SendResult result = connectionService.send("conn-1", message).toCompletableFuture().join();

        assertThat(result.status()).isEqualTo(SendStatus.SUCCEEDED);
        assertThat(result.route()).isEqualTo(SendRoute.LOCAL);
        assertThat((Object) ((EmbeddedChannel) channel).readOutbound()).isSameAs(message);
        verify(connectionDirectory, never()).getNodeId("conn-1");
    }

    @Test
    void shouldExposeLocalChannelWriteFailure() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        Channel channel = new EmbeddedChannel(new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
                promise.setFailure(new IllegalStateException("write failed"));
            }
        });
        when(localChannelRegistry.getChannel("conn-1")).thenReturn(channel);

        DefaultConnectionService connectionService = new DefaultConnectionService("node-a", localChannelRegistry,
                mock(ConnectionDirectory.class), mock(CrossNodeMessageRouter.class));

        SendResult result = connectionService.send("conn-1", new StringMessage("hello")).toCompletableFuture().join();

        assertThat(result.status()).isEqualTo(SendStatus.FAILED);
        assertThat(result.failureMessage()).contains("write failed");
    }

    @Test
    void shouldRouteMessageToRemoteNode() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        ConnectionDirectory connectionDirectory = mock(ConnectionDirectory.class);
        CrossNodeMessageRouter crossNodeMessageRouter = mock(CrossNodeMessageRouter.class);
        StringMessage message = new StringMessage("hello");
        when(connectionDirectory.getNodeId("conn-2")).thenReturn("node-b");
        when(crossNodeMessageRouter.sendToRemote("conn-2", "node-b", message)).thenReturn(CompletableFuture
            .completedFuture(SendResult.succeeded("node-b", SendTargetType.NODE, SendRoute.REMOTE)));

        DefaultConnectionService connectionService = new DefaultConnectionService("node-a", localChannelRegistry,
                connectionDirectory, crossNodeMessageRouter);

        SendResult result = connectionService.send("conn-2", message).toCompletableFuture().join();

        assertThat(result).isEqualTo(SendResult.succeeded("conn-2", SendTargetType.CONNECTION, SendRoute.REMOTE));
    }

    @Test
    void shouldExposeRemoteFailureAndMissingTarget() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        ConnectionDirectory connectionDirectory = mock(ConnectionDirectory.class);
        CrossNodeMessageRouter crossNodeMessageRouter = mock(CrossNodeMessageRouter.class);
        StringMessage message = new StringMessage("hello");
        when(connectionDirectory.getNodeId("conn-2")).thenReturn("node-b");
        when(crossNodeMessageRouter.sendToRemote("conn-2", "node-b", message))
            .thenReturn(CompletableFuture.completedFuture(SendResult.failed("node-b", SendTargetType.NODE,
                    SendRoute.REMOTE, SendStatus.FAILED, "remote rejected")));

        DefaultConnectionService connectionService = new DefaultConnectionService("node-a", localChannelRegistry,
                connectionDirectory, crossNodeMessageRouter);

        SendResult remoteFailure = connectionService.send("conn-2", message).toCompletableFuture().join();
        SendResult missingTarget = connectionService.send("conn-3", message).toCompletableFuture().join();

        assertThat(remoteFailure.status()).isEqualTo(SendStatus.FAILED);
        assertThat(remoteFailure.failureMessage()).isEqualTo("remote rejected");
        assertThat(missingTarget.status()).isEqualTo(SendStatus.TARGET_NOT_FOUND);
        assertThat(missingTarget.route()).isEqualTo(SendRoute.NONE);
    }

    @Test
    void shouldKeepBatchResultOrder() {
        DefaultConnectionService connectionService = new DefaultConnectionService("node-a",
                mock(LocalChannelRegistry.class), mock(ConnectionDirectory.class), mock(CrossNodeMessageRouter.class));

        BatchSendResult result = connectionService
            .sendToMultiple(List.of("conn-2", "conn-1"), new StringMessage("batch"))
            .toCompletableFuture()
            .join();

        assertThat(result.results()).extracting(SendResult::target).containsExactly("conn-2", "conn-1");
    }

    @Test
    void shouldBroadcastToLocalChannelsAndRemoteNodes() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        ConnectionDirectory connectionDirectory = mock(ConnectionDirectory.class);
        CrossNodeMessageRouter crossNodeMessageRouter = mock(CrossNodeMessageRouter.class);
        Channel activeChannel = successfulChannel("conn-1");
        Channel inactiveChannel = mock(Channel.class);
        StringMessage message = new StringMessage("broadcast");
        when(localChannelRegistry.getChannels()).thenReturn(List.of(activeChannel, inactiveChannel));
        when(inactiveChannel.isActive()).thenReturn(false);
        when(connectionDirectory.getAllNodeIds()).thenReturn(List.of("node-a", "node-b", "node-b", "node-c"));
        when(crossNodeMessageRouter.broadcastToRemote(List.of("node-b", "node-c"), message))
            .thenReturn(CompletableFuture.completedFuture(
                    List.of(SendResult.succeeded("node-b", SendTargetType.NODE, SendRoute.REMOTE), SendResult.failed(
                            "node-c", SendTargetType.NODE, SendRoute.REMOTE, SendStatus.FAILED, "node unavailable"))));

        DefaultConnectionService connectionService = new DefaultConnectionService("node-a", localChannelRegistry,
                connectionDirectory, crossNodeMessageRouter);

        BroadcastResult result = connectionService.broadcast(message).toCompletableFuture().join();

        assertThat(result.localAttemptedCount()).isEqualTo(1);
        assertThat(result.localSucceededCount()).isEqualTo(1);
        assertThat(result.remoteNodeAttemptedCount()).isEqualTo(2);
        assertThat(result.remoteNodeAcceptedCount()).isEqualTo(1);
        assertThat(result.failures()).hasSize(1);
    }

    @Test
    void shouldBuildConnectionStatisticsWithDirectoryFallback() {
        LocalChannelRegistry localChannelRegistry = mock(LocalChannelRegistry.class);
        ConnectionDirectory connectionDirectory = mock(ConnectionDirectory.class);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        when(localChannelRegistry.size()).thenReturn(2);
        when(localChannelRegistry.countActiveChannels()).thenReturn(1L);
        when(localChannelRegistry.getConnectionIds()).thenReturn(List.of("conn-1", "conn-2"));
        when(connectionDirectory.getAllConnectionIds()).thenThrow(new IllegalStateException("目录不可用"));
        when(connectionDirectory.getAllNodeIds()).thenReturn(List.of("node-a", "node-b"));

        DefaultConnectionService connectionService = new DefaultConnectionService("node-a", localChannelRegistry,
                connectionDirectory, mock(CrossNodeMessageRouter.class),
                new NettyRuntimeMetricsRecorder(meterRegistry));

        ConnectionStatistics statistics = connectionService.getConnectionStatistics();

        assertThat(statistics.nodeId()).isEqualTo("node-a");
        assertThat(statistics.localConnectionCount()).isEqualTo(2);
        assertThat(statistics.localActiveConnectionCount()).isEqualTo(1L);
        assertThat(statistics.totalConnectionCount()).isEqualTo(2);
        assertThat(statistics.totalNodeCount()).isEqualTo(2);
        assertThat(statistics.localConnectionIds()).containsExactly("conn-1", "conn-2");
        assertThat(meterRegistry.get("netty.connection.route.failures.total")
            .tag("action", "directory_fallback")
            .counter()
            .count()).isEqualTo(1.0);
    }

    @SuppressWarnings("unchecked")
    private Channel successfulChannel(String connectionId) {
        Channel channel = new EmbeddedChannel();
        channel.attr(ChannelAttributes.CONNECTION_ID).set(connectionId);
        return channel;
    }

}
