package org.dw.ai.web.dto;

/**
 * Web starter 的 SSE 事件模型。
 */
public record AgentSseEvent(
        String type,
        Object payload) {
}
