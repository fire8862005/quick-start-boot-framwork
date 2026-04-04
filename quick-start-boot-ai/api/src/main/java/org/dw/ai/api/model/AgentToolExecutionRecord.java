package org.dw.ai.api.model;

import java.time.LocalDateTime;

/**
 * 工具执行记录。
 */
public record AgentToolExecutionRecord(
        String executionId,
        String runId,
        String nodeId,
        String toolCallId,
        String toolName,
        String argumentsJson,
        boolean success,
        String resultJson,
        String errorMessage,
        LocalDateTime startedAt,
        LocalDateTime finishedAt) {
}
