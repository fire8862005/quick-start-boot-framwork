package org.dw.netty.core.management;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.message.BatchSendResult;
import org.dw.netty.api.message.BroadcastResult;
import org.dw.netty.api.message.ConnectionStatistics;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.api.message.SendRoute;
import org.dw.netty.api.message.SendStatus;
import org.dw.netty.api.message.SendTargetType;
import org.dw.netty.core.message.SendResultPromise;

import io.netty.channel.Channel;
import lombok.extern.slf4j.Slf4j;

/**
 * 默认连接服务实现。
 * <p>
 * 通过组合 `LocalChannelRegistry`、`ConnectionDirectory` 与 `CrossNodeMessageRouter`
 * 为上层提供连接注册、消息投递与统计查询能力。
 */
@Slf4j
public class DefaultConnectionService implements ConnectionRegistrationService, ConnectionMessagingService {

    /**
     * 当前节点ID。
     */
    private final String nodeId;

    /**
     * 本地连接注册表。
     */
    private final LocalChannelRegistry localChannelRegistry;

    /**
     * 连接目录。
     */
    private final ConnectionDirectory connectionDirectory;

    /**
     * 跨节点消息路由器。
     */
    private final CrossNodeMessageRouter crossNodeMessageRouter;

    private final org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder;

    public DefaultConnectionService(String nodeId, LocalChannelRegistry localChannelRegistry,
            ConnectionDirectory connectionDirectory, CrossNodeMessageRouter crossNodeMessageRouter) {
        this(nodeId, localChannelRegistry, connectionDirectory, crossNodeMessageRouter, null);
    }

    public DefaultConnectionService(String nodeId, LocalChannelRegistry localChannelRegistry,
            ConnectionDirectory connectionDirectory, CrossNodeMessageRouter crossNodeMessageRouter,
            org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        this.nodeId = nodeId;
        this.localChannelRegistry = localChannelRegistry;
        this.connectionDirectory = connectionDirectory;
        this.crossNodeMessageRouter = crossNodeMessageRouter != null ? crossNodeMessageRouter
                : new NoopCrossNodeMessageRouter();
        this.nettyRuntimeMetricsRecorder = nettyRuntimeMetricsRecorder;
    }

    @Override
    public boolean registerConnection(String connectionId, Channel channel) {
        if (connectionId == null || channel == null) {
            return false;
        }

        try {
            // 本地注册成功后，再把连接写入目录；任一步失败都要回滚，避免本地和目录状态不一致。
            boolean registered = localChannelRegistry.registerConnection(connectionId, channel);
            if (!registered) {
                return false;
            }

            String remoteAddress = channel.remoteAddress() != null ? channel.remoteAddress().toString() : "unknown";
            boolean directoryRegistered = connectionDirectory.registerConnection(connectionId, nodeId, remoteAddress);
            if (!directoryRegistered) {
                localChannelRegistry.unregisterConnection(connectionId);
                return false;
            }

            return true;
        }
        catch (Exception e) {
            localChannelRegistry.unregisterConnection(connectionId);
            log.error("注册连接失败: connectionId={}", connectionId, e);
            return false;
        }
    }

    @Override
    public boolean unregisterConnection(String connectionId) {
        if (connectionId == null) {
            return false;
        }

        try {
            boolean localRemoved = localChannelRegistry.unregisterConnection(connectionId);
            boolean directoryRemoved = connectionDirectory.unregisterConnection(connectionId);
            return localRemoved || directoryRemoved;
        }
        catch (Exception e) {
            log.error("注销连接失败: connectionId={}", connectionId, e);
            return false;
        }
    }

    @Override
    public CompletionStage<SendResult> send(String connectionId, Message message) {
        requireText(connectionId, "connectionId");
        Objects.requireNonNull(message, "message must not be null");

        Channel channel = localChannelRegistry.getChannel(connectionId);
        if (channel != null && channel.isActive()) {
            return writeLocal(connectionId, channel, message);
        }

        try {
            String targetNodeId = connectionDirectory.getNodeId(connectionId);
            if (targetNodeId != null && !targetNodeId.equals(nodeId)) {
                // 本地没找到，但目录显示连接在远端节点时，转交跨节点路由器投递。
                return crossNodeMessageRouter.sendToRemote(connectionId, targetNodeId, message)
                    .thenApply(remoteResult -> new SendResult(connectionId, SendTargetType.CONNECTION, SendRoute.REMOTE,
                            remoteResult.status(), remoteResult.failureMessage()));
            }
        }
        catch (Exception e) {
            recordRouteFailure("route_lookup_failed");
            log.warn("查询连接目录失败，无法发送消息: connectionId={}", connectionId, e);
            return completedFailure(connectionId, SendRoute.NONE, "route lookup failed: " + e.getMessage());
        }

        recordRouteFailure("connection_not_found");
        log.warn("无法发送消息，未找到可用连接: connectionId={}", connectionId);
        return CompletableFuture.completedFuture(SendResult.failed(connectionId, SendTargetType.CONNECTION,
                SendRoute.NONE, SendStatus.TARGET_NOT_FOUND, "connection not found"));
    }

    @Override
    public CompletionStage<BatchSendResult> sendToMultiple(List<String> connectionIds, Message message) {
        Objects.requireNonNull(connectionIds, "connectionIds must not be null");
        Objects.requireNonNull(message, "message must not be null");
        List<CompletableFuture<SendResult>> futures = connectionIds.stream()
            .map(connectionId -> send(connectionId, message).toCompletableFuture())
            .toList();
        return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
            .thenApply(ignored -> new BatchSendResult(futures.stream().map(CompletableFuture::join).toList()));
    }

    @Override
    public CompletionStage<BroadcastResult> broadcast(Message message) {
        Objects.requireNonNull(message, "message must not be null");
        List<CompletableFuture<SendResult>> localFutures = new ArrayList<>();
        for (Channel channel : localChannelRegistry.getChannels()) {
            if (channel != null && channel.isActive()) {
                String connectionId = channel.attr(org.dw.netty.api.constant.ChannelAttributes.CONNECTION_ID).get();
                if (connectionId == null || connectionId.isBlank()) {
                    // 注册属性尚未建立时仍使用稳定的 Netty 通道标识，保证失败结果始终可定位目标。
                    connectionId = channel.id().asLongText();
                }
                localFutures.add(writeLocal(connectionId, channel, message).toCompletableFuture());
            }
        }

        List<String> remoteNodeIds = collectRemoteNodeIds();
        CompletionStage<List<SendResult>> remoteStage = remoteNodeIds.isEmpty()
                ? CompletableFuture.completedFuture(List.of())
                : crossNodeMessageRouter.broadcastToRemote(remoteNodeIds, message);
        CompletableFuture<Void> localDone = CompletableFuture.allOf(localFutures.toArray(CompletableFuture[]::new));
        return localDone.thenCombine(remoteStage, (ignored, remoteResults) -> {
            List<SendResult> localResults = localFutures.stream().map(CompletableFuture::join).toList();
            List<SendResult> failures = new ArrayList<>();
            localResults.stream().filter(result -> !result.successful()).forEach(failures::add);
            remoteResults.stream().filter(result -> !result.successful()).forEach(failures::add);
            return new BroadcastResult(localResults.size(),
                    (int) localResults.stream().filter(SendResult::successful).count(), remoteNodeIds.size(),
                    (int) remoteResults.stream().filter(SendResult::successful).count(), failures);
        });
    }

    @Override
    public List<String> getAllConnectionIds() {
        try {
            return connectionDirectory.getAllConnectionIds();
        }
        catch (Exception e) {
            recordRouteFailure("directory_fallback");
            log.warn("获取全量连接ID失败，回退到本地连接列表", e);
            return localChannelRegistry.getConnectionIds();
        }
    }

    @Override
    public int getAllConnectionCount() {
        return getAllConnectionIds().size();
    }

    @Override
    public ConnectionStatistics getConnectionStatistics() {
        return new ConnectionStatistics(nodeId, localChannelRegistry.size(), localChannelRegistry.countActiveChannels(),
                getAllConnectionCount(), localChannelRegistry.getConnectionIds(), getAllNodeCount());
    }

    private CompletionStage<SendResult> writeLocal(String connectionId, Channel channel, Message message) {
        SendResultPromise promise = new SendResultPromise(channel);
        CompletableFuture<SendResult> result = new CompletableFuture<>();
        promise.addListener(future -> {
            if (promise.rejected()) {
                result.complete(SendResult.failed(connectionId, SendTargetType.CONNECTION, SendRoute.LOCAL,
                        SendStatus.REJECTED, promise.rejectionReason()));
            }
            else if (future.isSuccess()) {
                result.complete(SendResult.succeeded(connectionId, SendTargetType.CONNECTION, SendRoute.LOCAL));
            }
            else {
                result.complete(
                        SendResult.failed(connectionId, SendTargetType.CONNECTION, SendRoute.LOCAL, SendStatus.FAILED,
                                future.cause() == null ? "unknown write failure" : future.cause().getMessage()));
            }
        });
        channel.writeAndFlush(message, promise);
        return result;
    }

    private CompletionStage<SendResult> completedFailure(String target, SendRoute route, String message) {
        return CompletableFuture
            .completedFuture(SendResult.failed(target, SendTargetType.CONNECTION, route, SendStatus.FAILED, message));
    }

    private void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }

    private List<String> collectRemoteNodeIds() {
        List<String> remoteNodeIds = new ArrayList<>();
        try {
            List<String> allNodeIds = connectionDirectory.getAllNodeIds();
            if (allNodeIds == null || allNodeIds.isEmpty()) {
                return remoteNodeIds;
            }

            for (String targetNodeId : allNodeIds) {
                if (targetNodeId == null || targetNodeId.isBlank() || targetNodeId.equals(nodeId)) {
                    continue;
                }
                if (!remoteNodeIds.contains(targetNodeId)) {
                    // 这里手工去重，避免目录实现返回重复节点时导致远端广播放大。
                    remoteNodeIds.add(targetNodeId);
                }
            }
        }
        catch (Exception e) {
            recordRouteFailure("node_list_failed");
            log.warn("获取远端节点列表失败", e);
        }
        return remoteNodeIds;
    }

    private int getAllNodeCount() {
        try {
            List<String> allNodeIds = connectionDirectory.getAllNodeIds();
            return allNodeIds != null ? allNodeIds.size() : 1;
        }
        catch (Exception e) {
            recordRouteFailure("node_count_failed");
            log.warn("获取节点统计失败", e);
            return 1;
        }
    }

    private void recordRouteFailure(String action) {
        if (nettyRuntimeMetricsRecorder != null) {
            nettyRuntimeMetricsRecorder.recordConnectionRouteFailure(action);
        }
    }

}
