package org.dw.netty.core.management;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import org.dw.netty.common.message.Message;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;

import io.netty.channel.Channel;
import lombok.extern.slf4j.Slf4j;

/**
 * 基于Redis的分布式连接管理器
 * <p>
 * 使用Redis作为中央存储，实现跨节点的连接管理。
 * 适用于多节点部署环境，支持跨节点的连接查找和消息发送。
 * 
 * @author praying
 * @date 2024/08/28
 */
@Slf4j
public class RedisDistributedConnectionManager implements DistributedConnectionManager {
    
    /**
     * Redis中连接映射的键前缀
     */
    private static final String CONNECTION_KEY_PREFIX = "netty:connection:";
    
    /**
     * Redis中节点列表的键
     */
    private static final String NODES_KEY = "netty:nodes";
    
    /**
     * Redis中节点心跳的键前缀
     */
    private static final String NODE_HEARTBEAT_PREFIX = "netty:node:heartbeat:";
    
    /**
     * 节点心跳超时时间（秒）
     */
    private static final long NODE_HEARTBEAT_TIMEOUT = 30;
    
    /**
     * 当前节点ID
     */
    private final String nodeId;
    
    /**
     * Redis模板
     */
    private final StringRedisTemplate redisTemplate;
    
    /**
     * 本地连接缓存
     */
    private final ConcurrentHashMap<String, Channel> localConnections = new ConcurrentHashMap<>();
    
    /**
     * 心跳定时器
     */
    private final Thread heartbeatThread;
    
    /**
     * 是否运行中
     */
    private volatile boolean running = true;
    
    /**
     * 构造函数
     * 
     * @param redisTemplate Redis模板
     * @param configNodeId 节点ID
     */
    public RedisDistributedConnectionManager(
            StringRedisTemplate redisTemplate,
            @Value("${netty.node-id:#{null}}") String configNodeId) {
        
        this.redisTemplate = redisTemplate;
        this.nodeId = configNodeId != null && !configNodeId.isEmpty() 
                ? configNodeId 
                : generateNodeId();
        
        // 注册节点
        registerNode();
        
        // 启动心跳线程
        this.heartbeatThread = new Thread(this::heartbeatTask);
        this.heartbeatThread.setDaemon(true);
        this.heartbeatThread.setName("netty-node-heartbeat");
        this.heartbeatThread.start();
        
        log.info("初始化Redis分布式连接管理器，节点ID: {}", this.nodeId);
    }
    
    /**
     * 生成随机节点ID
     * 
     * @return 节点ID
     */
    private String generateNodeId() {
        return "node-" + UUID.randomUUID().toString().substring(0, 8);
    }
    
    /**
     * 注册节点
     */
    private void registerNode() {
        try {
            redisTemplate.opsForSet().add(NODES_KEY, nodeId);
            updateHeartbeat();
            log.info("节点已注册到Redis: {}", nodeId);
        } catch (Exception e) {
            log.error("节点注册失败: {}", e.getMessage(), e);
        }
    }
    
    /**
     * 更新心跳
     */
    private void updateHeartbeat() {
        try {
            redisTemplate.opsForValue().set(
                    NODE_HEARTBEAT_PREFIX + nodeId, 
                    String.valueOf(System.currentTimeMillis()),
                    NODE_HEARTBEAT_TIMEOUT,
                    TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("更新节点心跳失败: {}", e.getMessage());
        }
    }
    
    /**
     * 心跳任务
     */
    private void heartbeatTask() {
        while (running) {
            try {
                updateHeartbeat();
                cleanupStaleNodes();
                Thread.sleep(NODE_HEARTBEAT_TIMEOUT * 1000 / 3);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.warn("心跳任务异常: {}", e.getMessage());
            }
        }
    }
    
    /**
     * 清理过期节点
     */
    private void cleanupStaleNodes() {
        try {
            Set<String> nodes = redisTemplate.opsForSet().members(NODES_KEY);
            if (nodes == null) return;
            
            for (String node : nodes) {
                String heartbeatKey = NODE_HEARTBEAT_PREFIX + node;
                Boolean exists = redisTemplate.hasKey(heartbeatKey);
                if (exists == null || !exists) {
                    // 节点心跳已过期，移除节点
                    redisTemplate.opsForSet().remove(NODES_KEY, node);
                    log.info("移除过期节点: {}", node);
                }
            }
        } catch (Exception e) {
            log.warn("清理过期节点失败: {}", e.getMessage());
        }
    }
    
    /**
     * 构建连接键
     * 
     * @param connectionId 连接ID
     * @return Redis键
     */
    private String buildConnectionKey(String connectionId) {
        return CONNECTION_KEY_PREFIX + connectionId;
    }

    @Override
    public boolean registerConnection(String connectionId, Channel channel) {
        if (connectionId == null || channel == null) {
            return false;
        }
        
        try {
            // 存储连接信息到Redis
            String connectionKey = buildConnectionKey(connectionId);
            Map<String, String> connectionInfo = new HashMap<>();
            connectionInfo.put("nodeId", nodeId);
            connectionInfo.put("remoteAddress", channel.remoteAddress().toString());
            connectionInfo.put("timestamp", String.valueOf(System.currentTimeMillis()));
            
            redisTemplate.opsForHash().putAll(connectionKey, connectionInfo);
            redisTemplate.expire(connectionKey, 1, TimeUnit.HOURS);
            
            // 存储到本地缓存
            localConnections.put(connectionId, channel);
            
            log.debug("注册连接到Redis: {} -> {}", connectionId, nodeId);
            return true;
        } catch (Exception e) {
            log.error("注册连接到Redis失败: {}", e.getMessage(), e);
            return false;
        }
    }

    @Override
    public boolean unregisterConnection(String connectionId) {
        if (connectionId == null) {
            return false;
        }
        
        try {
            // 从Redis中删除连接信息
            String connectionKey = buildConnectionKey(connectionId);
            redisTemplate.delete(connectionKey);
            
            // 从本地缓存中移除
            localConnections.remove(connectionId);
            
            log.debug("从Redis注销连接: {}", connectionId);
            return true;
        } catch (Exception e) {
            log.error("从Redis注销连接失败: {}", e.getMessage(), e);
            return false;
        }
    }

    @Override
    public boolean exists(String connectionId) {
        if (connectionId == null) {
            return false;
        }
        
        try {
            String connectionKey = buildConnectionKey(connectionId);
            Boolean exists = redisTemplate.hasKey(connectionKey);
            return exists != null && exists;
        } catch (Exception e) {
            log.warn("检查连接是否存在失败: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public String getNodeId(String connectionId) {
        if (connectionId == null) {
            return null;
        }
        
        try {
            String connectionKey = buildConnectionKey(connectionId);
            Object nodeIdObj = redisTemplate.opsForHash().get(connectionKey, "nodeId");
            return nodeIdObj != null ? nodeIdObj.toString() : null;
        } catch (Exception e) {
            log.warn("获取连接所在节点失败: {}", e.getMessage());
            return null;
        }
    }

    @Override
    public Channel getLocalChannel(String connectionId) {
        return localConnections.get(connectionId);
    }

    @Override
    public boolean sendMessage(String connectionId, Message message) {
        if (connectionId == null) {
            return false;
        }
        
        // 检查连接是否在本节点
        Channel channel = getLocalChannel(connectionId);
        if (channel != null && channel.isActive()) {
            // 本地连接，直接发送
            channel.writeAndFlush(message);
            return true;
        }

        //TODO
        // 连接不在本节点，需要通过消息队列发送
        // 此处需要实现跨节点消息发送机制，例如使用Redis发布订阅
        log.warn("连接不在本节点，暂不支持跨节点发送消息: {}", connectionId);
        return false;
    }

    @Override
    public void sendToMultipleByIds(List<String> connectionIds, Message message) {
        connectionIds.forEach(connectionId -> sendMessage(connectionId, message));
    }

    @Override
    public int broadcast(Message message) {
        int count = 0;
        
        // 广播到本节点的所有连接
        for (Channel channel : localConnections.values()) {
            if (channel.isActive()) {
                channel.writeAndFlush(message);
                count++;
            }
        }

        //TODO
        // 此处需要实现跨节点广播机制
        log.debug("广播消息到本节点 {} 个连接", count);
        return count;
    }

    @Override
    public String getCurrentNodeId() {
        return nodeId;
    }

    @Override
    public List<String> getAllNodeIds() {
        try {
            Set<String> nodes = redisTemplate.opsForSet().members(NODES_KEY);
            return nodes != null ? new ArrayList<>(nodes) : new ArrayList<>();
        } catch (Exception e) {
            log.warn("获取所有节点ID失败: {}", e.getMessage());
            List<String> result = new ArrayList<>();
            result.add(nodeId);
            return result;
        }
    }

    @Override
    public List<String> getLocalConnectionIds() {
        return new ArrayList<>(localConnections.keySet());
    }

    @Override
    public List<String> getAllConnectionIds() {
        try {
            Set<String> keys = redisTemplate.keys(CONNECTION_KEY_PREFIX + "*");
            if (keys == null || keys.isEmpty()) {
                return new ArrayList<>();
            }
            
            List<String> connectionIds = new ArrayList<>();
            for (String key : keys) {
                connectionIds.add(key.substring(CONNECTION_KEY_PREFIX.length()));
            }
            return connectionIds;
        } catch (Exception e) {
            log.warn("获取所有连接ID失败: {}", e.getMessage());
            return getLocalConnectionIds();
        }
    }

    @Override
    public int getAllConnectionIdsCount() {
        return getAllConnectionIds().size();
    }

    @Override
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("nodeId", nodeId);
        stats.put("localConnections", localConnections.size());
        
        try {
            stats.put("totalConnections", getAllConnectionIds().size());
            stats.put("totalNodes", getAllNodeIds().size());
        } catch (Exception e) {
            log.warn("获取统计信息失败: {}", e.getMessage());
            stats.put("totalConnections", localConnections.size());
            stats.put("totalNodes", 1);
        }
        
        return stats;
    }
    
    /**
     * 关闭管理器
     */
    public void shutdown() {
        running = false;
        if (heartbeatThread != null) {
            heartbeatThread.interrupt();
        }
        
        try {
            // 从Redis中移除节点
            redisTemplate.opsForSet().remove(NODES_KEY, nodeId);
            redisTemplate.delete(NODE_HEARTBEAT_PREFIX + nodeId);
            log.info("节点已从Redis中移除: {}", nodeId);
        } catch (Exception e) {
            log.warn("从Redis移除节点失败: {}", e.getMessage());
        }
    }
} 