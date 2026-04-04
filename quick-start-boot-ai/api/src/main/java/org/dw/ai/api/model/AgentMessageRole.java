package org.dw.ai.api.model;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 对话消息角色。
 */
@Getter
@RequiredArgsConstructor
public enum AgentMessageRole {

    USER("USER"),
    ASSISTANT("ASSISTANT"),
    SYSTEM("SYSTEM"),
    TOOL("TOOL");

    @JsonValue
    private final String code;

}
