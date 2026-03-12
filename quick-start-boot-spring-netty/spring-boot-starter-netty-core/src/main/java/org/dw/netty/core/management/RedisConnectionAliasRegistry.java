package org.dw.netty.core.management;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 基于 Redis 的连接别名注册表实现。
 */
public class RedisConnectionAliasRegistry implements ConnectionAliasRegistry {

    /**
     * Redis 别名键前缀。
     */
    private static final String ALIAS_KEY_PREFIX = "netty:alias:";

    /**
     * 连接下挂别名集合键前缀。
     */
    private static final String CONNECTION_ALIAS_SET_PREFIX = "netty:connection:aliases:";

    private final StringRedisTemplate redisTemplate;

    public RedisConnectionAliasRegistry(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean bindAlias(String aliasNamespace, String alias, String connectionId) {
        if (!isValidAlias(aliasNamespace, alias, connectionId)) {
            return false;
        }

        String aliasKey = buildAliasKey(aliasNamespace, alias);
        String aliasMarker = buildAliasMarker(aliasNamespace, alias);
        String previousConnectionId = redisTemplate.opsForValue().get(aliasKey);
        if (previousConnectionId != null && !previousConnectionId.equals(connectionId)) {
            redisTemplate.opsForSet().remove(buildConnectionAliasSetKey(previousConnectionId), aliasMarker);
        }

        redisTemplate.opsForValue().set(aliasKey, connectionId);
        redisTemplate.opsForSet().add(buildConnectionAliasSetKey(connectionId), aliasMarker);
        return true;
    }

    @Override
    public boolean unbindAlias(String aliasNamespace, String alias) {
        if (aliasNamespace == null || aliasNamespace.isBlank() || alias == null || alias.isBlank()) {
            return false;
        }

        String aliasKey = buildAliasKey(aliasNamespace, alias);
        String connectionId = redisTemplate.opsForValue().get(aliasKey);
        if (connectionId == null || connectionId.isBlank()) {
            return false;
        }

        redisTemplate.delete(aliasKey);
        redisTemplate.opsForSet().remove(buildConnectionAliasSetKey(connectionId), buildAliasMarker(aliasNamespace, alias));
        return true;
    }

    @Override
    public void unbindAll(String connectionId) {
        if (connectionId == null || connectionId.isBlank()) {
            return;
        }

        String aliasSetKey = buildConnectionAliasSetKey(connectionId);
        Set<String> aliasMarkers = redisTemplate.opsForSet().members(aliasSetKey);
        if (aliasMarkers == null || aliasMarkers.isEmpty()) {
            redisTemplate.delete(aliasSetKey);
            return;
        }

        List<String> aliasKeys = new ArrayList<>();
        for (String aliasMarker : aliasMarkers) {
            aliasKeys.add(ALIAS_KEY_PREFIX + aliasMarker);
        }
        redisTemplate.delete(aliasKeys);
        redisTemplate.delete(aliasSetKey);
    }

    @Override
    public String resolveConnectionId(String aliasNamespace, String alias) {
        if (aliasNamespace == null || aliasNamespace.isBlank() || alias == null || alias.isBlank()) {
            return null;
        }
        return redisTemplate.opsForValue().get(buildAliasKey(aliasNamespace, alias));
    }

    private boolean isValidAlias(String aliasNamespace, String alias, String connectionId) {
        return aliasNamespace != null
                && !aliasNamespace.isBlank()
                && alias != null
                && !alias.isBlank()
                && connectionId != null
                && !connectionId.isBlank();
    }

    private String buildAliasKey(String aliasNamespace, String alias) {
        return ALIAS_KEY_PREFIX + buildAliasMarker(aliasNamespace, alias);
    }

    private String buildAliasMarker(String aliasNamespace, String alias) {
        return aliasNamespace + ':' + alias;
    }

    private String buildConnectionAliasSetKey(String connectionId) {
        return CONNECTION_ALIAS_SET_PREFIX + connectionId;
    }
}
