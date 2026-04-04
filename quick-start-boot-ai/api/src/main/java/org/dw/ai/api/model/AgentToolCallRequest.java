package org.dw.ai.api.model;

/**
 * 模型发起的工具调用请求。
 */
public record AgentToolCallRequest(
        String id,
        String toolName,
        String argumentsJson) {
}
