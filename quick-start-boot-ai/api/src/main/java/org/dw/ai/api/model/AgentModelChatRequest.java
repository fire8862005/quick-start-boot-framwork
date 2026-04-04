package org.dw.ai.api.model;

import java.util.List;
import java.util.Map;

/**
 * 模型聊天请求。
 */
public record AgentModelChatRequest(
        String systemPrompt,
        List<AgentMessage> messages,
        List<AgentToolDescriptor> tools,
        Map<String, Object> metadata) {
}
