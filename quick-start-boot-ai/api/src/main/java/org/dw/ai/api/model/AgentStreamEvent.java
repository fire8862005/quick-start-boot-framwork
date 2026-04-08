package org.dw.ai.api.model;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 流式事件的统一载体，包含上下文、序列号、事件类型与载荷。
 */
public record AgentStreamEvent(
        String eventId,
        String runId,
        String workflowId,
        String agentId,
        String agentComponentId,
        String streamId,
        String parentStreamId,
        Long sequence,
        AgentStreamEventType eventType,
        AgentStreamPayloadType payloadType,
        Map<String, Object> payload,
        LocalDateTime recordedAt) {
}
