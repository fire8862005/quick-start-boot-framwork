package org.dw.ai.api.model;

import java.time.LocalDateTime;

/**
 * 工作流快照记录。
 */
public record AgentCheckpoint(
        String checkpointId,
        String runId,
        String workflowId,
        String nodeId,
        long sequence,
        String stateJson,
        LocalDateTime createdAt) {
}
