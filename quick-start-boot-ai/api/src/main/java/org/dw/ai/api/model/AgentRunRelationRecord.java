package org.dw.ai.api.model;

import java.time.LocalDateTime;

/**
 * parent/child run 关系记录。
 */
public record AgentRunRelationRecord(
        String runId,
        String parentRunId,
        String rootRunId,
        String parentAgentId,
        String childAgentId,
        String dispatchNodeId,
        String dispatchType,
        String routeKey,
        String specialistKind,
        LocalDateTime createdAt) {
}
