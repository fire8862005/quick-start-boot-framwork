package org.dw.ai.api.model;

import java.util.List;

/**
 * start/resume 返回的工作流结果摘要。
 */
public record AgentResponse(
        String runId,
        String workflowId,
        AgentRunStatus status,
        String currentNodeId,
        String outputText,
        String errorMessage,
        ApprovalRequest approvalRequest,
        List<String> waitingChildRunIds) {

    public AgentResponse(
            String runId,
            String workflowId,
            AgentRunStatus status,
            String currentNodeId,
            String outputText,
            String errorMessage,
            ApprovalRequest approvalRequest,
            String waitingChildRunId) {
        this(runId, workflowId, status, currentNodeId, outputText, errorMessage,
                approvalRequest,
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

    public AgentResponse {
        if (waitingChildRunIds == null) {
            waitingChildRunIds = List.of();
        }
        else {
            waitingChildRunIds = List.copyOf(waitingChildRunIds);
        }
    }
}
