package org.dw.ai.api.model;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 工具审批策略。
 */
@Getter
@RequiredArgsConstructor
public enum AgentToolApprovalMode {

    NONE("NONE"),
    AUTO("AUTO"),
    REQUIRED("REQUIRED");

    @JsonValue
    private final String code;

}
