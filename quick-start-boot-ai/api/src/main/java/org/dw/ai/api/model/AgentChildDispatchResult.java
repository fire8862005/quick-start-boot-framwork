package org.dw.ai.api.model;

/**
 * 子 agent 派发结果契约。
 */
public record AgentChildDispatchResult(
        String childRunId,
        String childAgentId,
        String parentRunId,
        String parentAgentId,
        String rootRunId,
        String rootAgentId,
        AgentResponse childResponse) {
}
