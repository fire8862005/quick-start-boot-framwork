package org.dw.netty.core.management;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.dw.netty.common.message.Message;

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

    public DefaultConnectionService(
            String nodeId,
            LocalChannelRegistry localChannelRegistry,
            ConnectionDirectory connectionDirectory,
            CrossNodeMessageRouter crossNodeMessageRouter) {
        this(nodeId, localChannelRegistry, connectionDirectory, crossNodeMessageRouter, null);
    }

    public DefaultConnectionService(
            String nodeId,
            LocalChannelRegistry localChannelRegistry,
            ConnectionDirectory connectionDirectory,
            CrossNodeMessageRouter crossNodeMessageRouter,
            org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        this.nodeId = nodeId;
        this.localChannelRegistry = localChannelRegistry;
        this.connectionDirectory = connectionDirectory;
        this.crossNodeMessageRouter = crossNodeMessageRouter != null
                ? crossNodeMessageRouter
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
        } catch (Exception e) {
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
        } catch (Exception e) {
            log.error("注销连接失败: connectionId={}", connectionId, e);
            return false;
        }
    }

    @Override
    public boolean sendMessage(String connectionId, Message message) {
        if (connectionId == null || message == null) {
            return false;
        }

        Channel channel = localChannelRegistry.getChannel(connectionId);
        if (channel != null && channel.isActive()) {
            // 本地命中优先直发，避免不必要地查目录或走跨节点路由。
            channel.writeAndFlush(message);
            return true;
        }

        try {
            String targetNodeId = connectionDirectory.getNodeId(connectionId);
            if (targetNodeId != null && !targetNodeId.equals(nodeId)) {
                // 本地没找到，但目录显示连接在远端节点时，转交跨节点路由器投递。
                boolean sent = crossNodeMessageRouter.sendToRemote(connectionId, targetNodeId, message);
                if (!sent) {
                    recordRouteFailure("remote_send_failed");
                }
                return sent;
            }
        } catch (Exception e) {
            recordRouteFailure("route_lookup_failed");
            log.warn("查询连接目录失败，无法发送消息: connectionId={}", connectionId, e);
            return false;
        }

        recordRouteFailure("connection_not_found");
        log.warn("无法发送消息，未找到可用连接: connectionId={}", connectionId);
        return false;
    }

    @Override
    public void sendToMultipleByIds(List<String> connectionIds, Message message) {
        if (connectionIds == null || connectionIds.isEmpty() || message == null) {
            return;
        }

        for (String connectionId : connectionIds) {
            sendMessage(connectionId, message);
        }
    }

    @Override
    public int broadcast(Message message) {
        if (message == null) {
            return 0;
        }

        int deliveredCount = 0;
        for (Channel channel : localChannelRegistry.getChannels()) {
            if (channel != null && channel.isActive()) {
                channel.writeAndFlush(message);
                deliveredCount++;
            }
        }

        // 广播先覆盖本地连接，再补远端节点，最终返回的是总投递次数。
        List<String> remoteNodeIds = collectRemoteNodeIds();
        if (!remoteNodeIds.isEmpty()) {
            try {
                deliveredCount += crossNodeMessageRouter.broadcastToRemote(remoteNodeIds, message);
            } catch (Exception e) {
                recordRouteFailure("remote_broadcast_failed");
                log.warn("跨节点广播失败: remoteNodeCount={}", remoteNodeIds.size(), e);
            }
        }

        return deliveredCount;
    }

    @Override
    public List<String> getAllConnectionIds() {
        try {
            return connectionDirectory.getAllConnectionIds();
        } catch (Exception e) {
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
    public Map<String, Object> getConnectionStatistics() {
        Map<String, Object> statistics = new HashMap<>();
        statistics.put("nodeId", nodeId);
        statistics.put("localConnections", localChannelRegistry.size());
        statistics.put("activeConnections", localChannelRegistry.countActiveChannels());
        statistics.put("totalConnections", getAllConnectionCount());
        statistics.put("connectionIds", localChannelRegistry.getConnectionIds());
        statistics.put("totalNodes", getAllNodeCount());
        return statistics;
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
        } catch (Exception e) {
            recordRouteFailure("node_list_failed");
            log.warn("获取远端节点列表失败", e);
        }
        return remoteNodeIds;
    }

    private int getAllNodeCount() {
        try {
            List<String> allNodeIds = connectionDirectory.getAllNodeIds();
            return allNodeIds != null ? allNodeIds.size() : 1;
        } catch (Exception e) {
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
