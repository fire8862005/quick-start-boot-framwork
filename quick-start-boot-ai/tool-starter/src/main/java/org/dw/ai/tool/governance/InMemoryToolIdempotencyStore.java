package org.dw.ai.tool.governance;

import java.util.Map;
import java.util.Optional;
import java.util.Collections;
import java.util.LinkedHashMap;

import org.dw.ai.api.model.AgentToolCallResult;

/**
 * 内存版工具幂等缓存。
 */
public class InMemoryToolIdempotencyStore implements ToolIdempotencyStore {

    private final Map<String, AgentToolCallResult> cache;

    public InMemoryToolIdempotencyStore(int maxEntries) {
        int normalizedMaxEntries = Math.max(1, maxEntries);
        this.cache = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, AgentToolCallResult> eldest) {
                return size() > normalizedMaxEntries;
            }
        });
    }

    @Override
    public Optional<AgentToolCallResult> get(String key) {
        return Optional.ofNullable(this.cache.get(key));
    }

    @Override
    public void put(String key, AgentToolCallResult result) {
        this.cache.put(key, result);
    }

}
