package org.dw.ai.api.model;

import java.time.LocalDateTime;

/**
 * parent/child run 关系记录。
 */
public record AgentRunRelationRecord(
        String childRunId,
        String parentRunId,
        String rootRunId,
        String parentAgentId,
        String childAgentId,
        String dispatchNodeId,
        String dispatchType,
        String routeKey,
        String specialistKind,
        String dispatchGroupId,
        LocalDateTime createdAt) {

    public AgentRunRelationRecord(
            String childRunId,
            String parentRunId,
            String rootRunId,
            String parentAgentId,
            String childAgentId,
            String dispatchNodeId,
            String dispatchType,
            String routeKey,
            String specialistKind,
            LocalDateTime createdAt) {
        this(childRunId, parentRunId, rootRunId, parentAgentId, childAgentId, dispatchNodeId, dispatchType,
                routeKey, specialistKind, null, createdAt);
    }
}
