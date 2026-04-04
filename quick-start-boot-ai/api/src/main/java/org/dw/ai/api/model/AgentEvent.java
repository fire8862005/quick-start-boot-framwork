package org.dw.ai.api.model;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Agent 运行时事件。
 */
public record AgentEvent(
        String name,
        String runId,
        String workflowId,
        String nodeId,
        LocalDateTime occurredAt,
        Map<String, Object> attributes) {
}
