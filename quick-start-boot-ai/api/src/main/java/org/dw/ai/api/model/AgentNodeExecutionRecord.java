package org.dw.ai.api.model;

import java.time.LocalDateTime;

/**
 * 节点执行记录。
 */
public record AgentNodeExecutionRecord(
        String executionId,
        String runId,
        String workflowId,
        String nodeId,
        AgentNodeStatus status,
        String routeKey,
        String errorMessage,
        LocalDateTime startedAt,
        LocalDateTime finishedAt) {
}
