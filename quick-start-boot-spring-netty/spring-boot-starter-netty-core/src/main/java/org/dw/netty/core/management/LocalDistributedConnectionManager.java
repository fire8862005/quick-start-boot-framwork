package org.dw.netty.core.management;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.netty.common.message.Message;
import org.springframework.beans.factory.annotation.Value;

import io.netty.channel.Channel;
import lombok.extern.slf4j.Slf4j;

/**
 * 本地分布式连接管理器实现
 * <p>
 * 提供单节点环境下的分布式连接管理功能。
 * 这是一个简化的实现，适用于开发和测试环境，
 * 或者不需要真正分布式功能的场景。
 * 
 * @author praying
 * @date 2024/08/28
 */
@Slf4j
public class LocalDistributedConnectionManager implements DistributedConnectionManager {
    
    /**
     * 当前节点ID
     */
    private final String nodeId;
    
    /**
     * 连接ID -> 通道的映射
     */
    private final ConcurrentHashMap<String, Channel> connectionMap = new ConcurrentHashMap<>();
    
    /**
     * 构造函数
     * 
     * @param configNodeId 从配置中注入的节点ID，如果为空则生成随机ID
     */
    public LocalDistributedConnectionManager(
            @Value("${netty.node-id:#{null}}") String configNodeId) {
        // 如果配置中没有指定节点ID，则生成一个随机ID
        this.nodeId = configNodeId != null && !configNodeId.isEmpty() 
                ? configNodeId 
                : generateNodeId();
        
        log.info("初始化本地分布式连接管理器，节点ID: {}", this.nodeId);
    }
    
    /**
     * 生成随机节点ID
     * 
     * @return 节点ID
     */
    private String generateNodeId() {
        return "node-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Override
    public boolean registerConnection(String connectionId, Channel channel) {
        if (connectionId == null || channel == null) {
            return false;
        }
        
        connectionMap.put(connectionId, channel);
        log.debug("注册连接: {} -> {}", connectionId, channel.id().asShortText());
        return true;
    }

    @Override
    public boolean unregisterConnection(String connectionId) {
        if (connectionId == null) {
            return false;
        }
        
        Channel channel = connectionMap.remove(connectionId);
        if (channel != null) {
            log.debug("注销连接: {}", connectionId);
            return true;
        }
        return false;
    }

    @Override
    public boolean exists(String connectionId) {
        return connectionId != null && connectionMap.containsKey(connectionId);
    }

    @Override
    public String getNodeId(String connectionId) {
        return exists(connectionId) ? nodeId : null;
    }

    @Override
    public Channel getLocalChannel(String connectionId) {
        return connectionMap.get(connectionId);
    }

    @Override
    public boolean sendMessage(String connectionId, Message message) {
        Channel channel = getLocalChannel(connectionId);
        if (channel != null && channel.isActive()) {
            channel.writeAndFlush(message);
            return true;
        }
        log.warn("无法发送消息，连接不存在或不活跃: {}", connectionId);
        return false;
    }

    @Override
    public void sendToMultipleByIds(List<String> connectionIds, Message message) {
        connectionIds.forEach(connectionId -> sendMessage(connectionId, message));
    }

    @Override
    public int broadcast(Message message) {
        int count = 0;
        for (Channel channel : connectionMap.values()) {
            if (channel.isActive()) {
                channel.writeAndFlush(message);
                count++;
            }
        }
        return count;
    }

    @Override
    public String getCurrentNodeId() {
        return nodeId;
    }

    @Override
    public List<String> getAllNodeIds() {
        // 本地实现只有一个节点
        List<String> nodes = new ArrayList<>();
        nodes.add(nodeId);
        return nodes;
    }

    @Override
    public List<String> getLocalConnectionIds() {
        return new ArrayList<>(connectionMap.keySet());
    }

    @Override
    public List<String> getAllConnectionIds() {
        // 本地实现中，所有连接都是本地连接
        return getLocalConnectionIds();
    }

    @Override
    public int getAllConnectionIdsCount() {
        return getAllConnectionIds().size();
    }

    @Override
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("nodeId", nodeId);
        stats.put("totalConnections", connectionMap.size());
        stats.put("activeConnections", connectionMap.values().stream()
                .filter(Channel::isActive)
                .count());
        stats.put("connectionIds", getLocalConnectionIds());
        return stats;
    }
} 