package org.dw.ai.api.model;

import java.time.LocalDateTime;
import java.util.List;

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
        List<String> waitingChildRunIds) {

    public AgentRunView(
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
        this(runId, workflowId, ownerId, sessionId, status, currentNodeId, outputText, errorMessage,
                createdAt, updatedAt, pendingApproval,
                waitingChildRunId == null ? List.of() : List.of(waitingChildRunId));
    }

    public String waitingChildRunId() {
        if (waitingChildRunIds == null || waitingChildRunIds.isEmpty()) {
            return null;
        }
        if (waitingChildRunIds.size() > 1) {
            throw new IllegalStateException("waitingChildRunId 不支持并行等待，请直接读取 waitingChildRunIds");
        }
        return waitingChildRunIds.get(0);
    }

    public AgentRunView {
        if (waitingChildRunIds == null) {
            waitingChildRunIds = List.of();
        }
        else {
            waitingChildRunIds = List.copyOf(waitingChildRunIds);
        }
    }
}
