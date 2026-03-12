package org.dw.netty.core.management;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 基于 Redis 的连接目录实现。
 */
public class RedisConnectionDirectory implements ConnectionDirectory {

    /**
     * Redis 中连接映射键前缀。
     */
    private static final String CONNECTION_KEY_PREFIX = "netty:connection:";

    /**
     * Redis 中节点集合键。
     */
    private static final String NODES_KEY = "netty:nodes";

    /**
     * 目录条目默认过期时间。
     */
    private static final long CONNECTION_TTL_HOURS = 1;

    private final StringRedisTemplate redisTemplate;

    public RedisConnectionDirectory(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean registerConnection(String connectionId, String nodeId, String remoteAddress) {
        if (connectionId == null || nodeId == null || nodeId.isBlank()) {
            return false;
        }

        String connectionKey = buildConnectionKey(connectionId);
        Map<String, String> connectionInfo = new HashMap<>();
        connectionInfo.put("nodeId", nodeId);
        connectionInfo.put("remoteAddress", remoteAddress == null ? "unknown" : remoteAddress);
        connectionInfo.put("timestamp", String.valueOf(System.currentTimeMillis()));

        redisTemplate.opsForHash().putAll(connectionKey, connectionInfo);
        redisTemplate.expire(connectionKey, CONNECTION_TTL_HOURS, TimeUnit.HOURS);
        return true;
    }

    @Override
    public boolean unregisterConnection(String connectionId) {
        if (connectionId == null) {
            return false;
        }
        return Boolean.TRUE.equals(redisTemplate.delete(buildConnectionKey(connectionId)));
    }

    @Override
    public boolean exists(String connectionId) {
        if (connectionId == null) {
            return false;
        }
        Boolean exists = redisTemplate.hasKey(buildConnectionKey(connectionId));
        return exists != null && exists;
    }

    @Override
    public String getNodeId(String connectionId) {
        if (connectionId == null) {
            return null;
        }
        Object nodeId = redisTemplate.opsForHash().get(buildConnectionKey(connectionId), "nodeId");
        return nodeId != null ? nodeId.toString() : null;
    }

    @Override
    public List<String> getAllConnectionIds() {
        Set<String> keys = redisTemplate.keys(CONNECTION_KEY_PREFIX + "*");
        if (keys == null || keys.isEmpty()) {
            return new ArrayList<>();
        }

        List<String> connectionIds = new ArrayList<>();
        for (String key : keys) {
            connectionIds.add(key.substring(CONNECTION_KEY_PREFIX.length()));
        }
        return connectionIds;
    }

    @Override
    public List<String> getAllNodeIds() {
        Set<String> nodeIds = redisTemplate.opsForSet().members(NODES_KEY);
        return nodeIds != null ? new ArrayList<>(nodeIds) : new ArrayList<>();
    }

    private String buildConnectionKey(String connectionId) {
        return CONNECTION_KEY_PREFIX + connectionId;
    }
}
