package org.dw.ai.api.model;

import java.time.LocalDateTime;

/**
 * 运行态持久化记录。
 */
public record AgentRunRecord(
        String runId,
        String workflowId,
        String ownerId,
        String sessionId,
        AgentRunStatus status,
        String currentNodeId,
        String outputText,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
