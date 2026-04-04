package org.dw.ai.api.model;

import java.util.Map;

/**
 * 工作流内的标准消息模型。
 */
public record AgentMessage(
        AgentMessageRole role,
        String content,
        Map<String, Object> metadata) {

    public AgentMessage(AgentMessageRole role, String content) {
        this(role, content, Map.of());
    }

}
