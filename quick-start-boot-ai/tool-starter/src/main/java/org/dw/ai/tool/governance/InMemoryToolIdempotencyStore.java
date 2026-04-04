package org.dw.ai.tool.governance;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.ai.api.model.AgentToolCallResult;

/**
 * 内存版工具幂等缓存。
 */
public class InMemoryToolIdempotencyStore implements ToolIdempotencyStore {

    private final Map<String, AgentToolCallResult> cache = new ConcurrentHashMap<>();

    @Override
    public Optional<AgentToolCallResult> get(String key) {
        return Optional.ofNullable(this.cache.get(key));
    }

    @Override
    public void put(String key, AgentToolCallResult result) {
        this.cache.put(key, result);
    }

}
