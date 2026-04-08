package org.dw.ai.api.model;

/**
 * Agent 流载荷类型枚举，描述事件中携带的内容格式。
 */
public enum AgentStreamPayloadType {
    NONE,
    TEXT_DELTA,
    REASONING_DELTA,
    TOOL_CALL_DELTA,
    STRUCTURED_JSON_DELTA,
    MESSAGE,
    STATUS,
    USAGE
}
