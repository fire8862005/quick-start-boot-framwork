package org.dw.ai.api.model;

/**
 * 模型流中的事件载体，向接收方暴露结构化载荷与序号。
 */
public record ModelStreamEvent(
        ModelStreamEventType eventType,
        AgentStreamPayloadType payloadType,
        Object payload,
        long sequence) {
}
