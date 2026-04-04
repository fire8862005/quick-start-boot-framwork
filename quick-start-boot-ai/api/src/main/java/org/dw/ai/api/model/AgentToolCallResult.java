package org.dw.ai.api.model;

/**
 * 工具调用结果。
 */
public record AgentToolCallResult(
        String toolCallId,
        String toolName,
        String resultJson,
        boolean success,
        String errorMessage) {
}
