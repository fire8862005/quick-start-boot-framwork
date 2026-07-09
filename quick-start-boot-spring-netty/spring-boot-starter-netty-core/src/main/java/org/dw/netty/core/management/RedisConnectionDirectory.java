package org.dw.netty.core.management;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.dw.netty.common.support.NettyProperties.ConnectionProperties.RedisProperties;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 基于 Redis 的连接目录实现。
 */
public class RedisConnectionDirectory implements ConnectionDirectory {

    private final StringRedisTemplate redisTemplate;
    private final String nodeId;
    private final RedisProperties redisProperties;

    public RedisConnectionDirectory(StringRedisTemplate redisTemplate, String nodeId, RedisProperties redisProperties) {
        this.redisTemplate = redisTemplate;
        this.nodeId = nodeId;
        this.redisProperties = redisProperties;
    }

    @Override
    public boolean registerConnection(String connectionId, String nodeId, String remoteAddress) {
        if (connectionId == null) {
            return false;
        }
        String resolvedNodeId = nodeId == null || nodeId.isBlank() ? this.nodeId : nodeId;

        String connectionKey = buildConnectionKey(connectionId);
        Map<String, String> connectionInfo = new HashMap<>();
        connectionInfo.put("nodeId", resolvedNodeId);
        connectionInfo.put("remoteAddress", remoteAddress == null ? "unknown" : remoteAddress);
        connectionInfo.put("timestamp", String.valueOf(System.currentTimeMillis()));

        redisTemplate.opsForHash().putAll(connectionKey, connectionInfo);
        redisTemplate.expire(connectionKey, redisProperties.getConnectionTtl());
        refreshNodeHeartbeat(resolvedNodeId);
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
        String keyPrefix = connectionKeyPrefix();
        return scanKeys(keyPrefix + "*").stream()
                .map(key -> key.substring(keyPrefix.length()))
                .toList();
    }

    @Override
    public List<String> getAllNodeIds() {
        String keyPrefix = nodeKeyPrefix();
        return scanKeys(keyPrefix + "*").stream()
                .map(key -> key.substring(keyPrefix.length()))
                .toList();
    }

    private String buildConnectionKey(String connectionId) {
        return connectionKeyPrefix() + connectionId;
    }

    private String buildNodeKey(String nodeId) {
        return nodeKeyPrefix() + nodeId;
    }

    private String connectionKeyPrefix() {
        return normalizedKeyPrefix() + ":connection:";
    }

    private String nodeKeyPrefix() {
        return normalizedKeyPrefix() + ":node:";
    }

    private String normalizedKeyPrefix() {
        String keyPrefix = redisProperties.getKeyPrefix();
        return keyPrefix == null || keyPrefix.isBlank() ? "netty" : keyPrefix;
    }

    private void refreshNodeHeartbeat(String nodeId) {
        String nodeKey = buildNodeKey(nodeId);
        redisTemplate.opsForHash().put(nodeKey, "timestamp", String.valueOf(System.currentTimeMillis()));
        redisTemplate.expire(nodeKey, redisProperties.getNodeTtl());
    }

    private List<String> scanKeys(String pattern) {
        List<String> keys = redisTemplate.execute((RedisConnection connection) -> {
            List<String> scannedKeys = new ArrayList<>();
            ScanOptions options = ScanOptions.scanOptions()
                    .match(pattern)
                    .count(redisProperties.getScanCount())
                    .build();
            try (Cursor<byte[]> cursor = connection.scan(options)) {
                while (cursor.hasNext()) {
                    scannedKeys.add(new String(cursor.next(), StandardCharsets.UTF_8));
                }
            }
            return scannedKeys;
        });
        return keys == null ? new ArrayList<>() : keys;
    }
}
