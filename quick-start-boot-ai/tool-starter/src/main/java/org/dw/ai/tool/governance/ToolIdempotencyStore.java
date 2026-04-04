package org.dw.ai.tool.governance;

import java.util.Optional;

import org.dw.ai.api.model.AgentToolCallResult;

/**
 * 工具幂等结果缓存。
 */
public interface ToolIdempotencyStore {

    Optional<AgentToolCallResult> get(String key);

    void put(String key, AgentToolCallResult result);

}
