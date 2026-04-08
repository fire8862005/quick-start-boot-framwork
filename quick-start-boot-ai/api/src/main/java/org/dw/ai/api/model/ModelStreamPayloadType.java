package org.dw.ai.api.model;

/**
 * 模型流载荷类型枚举，确保模型层事件契约与 Agent 层保持解耦。
 */
public enum ModelStreamPayloadType {
    TEXT_DELTA,
    REASONING_DELTA,
    TOOL_CALL_DELTA,
    STRUCTURED_JSON_DELTA,
    USAGE
}
