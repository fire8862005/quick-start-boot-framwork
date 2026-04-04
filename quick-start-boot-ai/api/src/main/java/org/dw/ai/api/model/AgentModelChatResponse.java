package org.dw.ai.api.model;

import java.util.List;

/**
 * 模型聊天结果。
 */
public record AgentModelChatResponse(
        String text,
        List<AgentToolCallRequest> toolCalls,
        Integer promptTokens,
        Integer completionTokens) {

    public boolean hasToolCalls() {
        return toolCalls != null && !toolCalls.isEmpty();
    }

}
