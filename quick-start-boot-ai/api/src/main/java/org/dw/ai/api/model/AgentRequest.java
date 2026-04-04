package org.dw.ai.api.model;

import java.util.Map;

/**
 * 发起一次工作流的请求模型。
 */
public record AgentRequest(
        String workflowId,
        String ownerId,
        String sessionId,
        String input,
        Map<String, Object> attributes) {

    public AgentRequest(String workflowId, String ownerId, String sessionId, String input) {
        this(workflowId, ownerId, sessionId, input, Map.of());
    }

}
