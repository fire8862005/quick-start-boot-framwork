package org.dw.ai.api.model;

/**
 * 工具执行上下文。
 */
public record AgentToolExecutionContext(
        String runId,
        String workflowId,
        String ownerId,
        String sessionId,
        String currentNodeId) {
}
