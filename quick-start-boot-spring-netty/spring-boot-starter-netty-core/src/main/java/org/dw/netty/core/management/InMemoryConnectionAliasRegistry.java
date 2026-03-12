package org.dw.netty.core.management;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 基于内存的连接别名注册表实现。
 */
public class InMemoryConnectionAliasRegistry implements ConnectionAliasRegistry {

    /**
     * 别名键 -> connectionId 映射。
     */
    private final ConcurrentHashMap<String, String> aliasToConnectionId = new ConcurrentHashMap<>();

    /**
     * connectionId -> 别名键集合。
     */
    private final ConcurrentHashMap<String, Set<String>> connectionToAliases = new ConcurrentHashMap<>();

    @Override
    public boolean bindAlias(String aliasNamespace, String alias, String connectionId) {
        if (!isValidAlias(aliasNamespace, alias, connectionId)) {
            return false;
        }

        String aliasKey = buildAliasKey(aliasNamespace, alias);
        String previousConnectionId = aliasToConnectionId.put(aliasKey, connectionId);
        if (previousConnectionId != null && !previousConnectionId.equals(connectionId)) {
            removeAliasFromConnection(previousConnectionId, aliasKey);
        }
        connectionToAliases.computeIfAbsent(connectionId, ignored -> ConcurrentHashMap.newKeySet()).add(aliasKey);
        return true;
    }

    @Override
    public boolean unbindAlias(String aliasNamespace, String alias) {
        if (aliasNamespace == null || aliasNamespace.isBlank() || alias == null || alias.isBlank()) {
            return false;
        }

        String aliasKey = buildAliasKey(aliasNamespace, alias);
        String connectionId = aliasToConnectionId.remove(aliasKey);
        if (connectionId == null) {
            return false;
        }
        removeAliasFromConnection(connectionId, aliasKey);
        return true;
    }

    @Override
    public void unbindAll(String connectionId) {
        if (connectionId == null || connectionId.isBlank()) {
            return;
        }
        Set<String> aliasKeys = connectionToAliases.remove(connectionId);
        if (aliasKeys == null || aliasKeys.isEmpty()) {
            return;
        }
        aliasKeys.forEach(aliasToConnectionId::remove);
    }

    @Override
    public String resolveConnectionId(String aliasNamespace, String alias) {
        if (aliasNamespace == null || aliasNamespace.isBlank() || alias == null || alias.isBlank()) {
            return null;
        }
        return aliasToConnectionId.get(buildAliasKey(aliasNamespace, alias));
    }

    private boolean isValidAlias(String aliasNamespace, String alias, String connectionId) {
        return aliasNamespace != null
                && !aliasNamespace.isBlank()
                && alias != null
                && !alias.isBlank()
                && connectionId != null
                && !connectionId.isBlank();
    }

    private void removeAliasFromConnection(String connectionId, String aliasKey) {
        connectionToAliases.computeIfPresent(connectionId, (key, aliases) -> {
            aliases.remove(aliasKey);
            return aliases.isEmpty() ? null : aliases;
        });
    }

    private String buildAliasKey(String aliasNamespace, String alias) {
        return aliasNamespace + ':' + alias;
    }
}
