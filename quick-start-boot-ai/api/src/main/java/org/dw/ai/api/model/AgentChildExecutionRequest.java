package org.dw.ai.api.model;

import java.util.Map;

/**
 * 子 agent 执行请求契约。
 */
public record AgentChildExecutionRequest(
        String workflowId,
        String input,
        String agentRole,
        Map<String, Object> attributes) {

    public AgentChildExecutionRequest(String workflowId, String input, String agentRole) {
        this(workflowId, input, agentRole, Map.of());
    }
}
