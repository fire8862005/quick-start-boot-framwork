package org.dw.ai.api.model;

import java.time.LocalDateTime;

/**
 * 运行态查询视图。
 */
public record AgentRunView(
        String runId,
        String workflowId,
        String ownerId,
        String sessionId,
        AgentRunStatus status,
        String currentNodeId,
        String outputText,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        ApprovalRequest pendingApproval,
        String waitingChildRunId) {
}
