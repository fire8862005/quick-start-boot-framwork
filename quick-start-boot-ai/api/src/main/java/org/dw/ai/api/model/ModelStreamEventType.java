package org.dw.ai.api.model;

/**
 * 模型子流事件类型，用于区分模型令牌流中的状态与载荷变化。
 */
public enum ModelStreamEventType {
    STREAM_STARTED,
    TEXT_DELTA,
    REASONING_DELTA,
    TOOL_CALL_STARTED,
    TOOL_CALL_NAME_DELTA,
    TOOL_CALL_ARGUMENTS_DELTA,
    TOOL_CALL_COMPLETED,
    USAGE_UPDATED,
    STREAM_COMPLETED
}
