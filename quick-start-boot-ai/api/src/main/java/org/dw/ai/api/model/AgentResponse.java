package org.dw.ai.api.model;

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
        String waitingChildRunId) {
}
