package org.dw.ai.api.model;

import java.time.LocalDateTime;

/**
 * 流式事件的统一载体，包含上下文、序列号、事件类型与载荷。
 */
public record AgentStreamEvent(
        String eventId,
        String runId,
        String workflowId,
        String agentId,
        String parentAgentId,
        String rootAgentId,
        String nodeId,
        String streamId,
        String parentStreamId,
        long sequence,
        AgentStreamEventType eventType,
        AgentStreamPayloadType payloadType,
        Object payload,
        LocalDateTime occurredAt) {
}
