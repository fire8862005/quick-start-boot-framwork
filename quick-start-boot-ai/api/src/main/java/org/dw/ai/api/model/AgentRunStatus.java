package org.dw.ai.api.model;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 工作流运行状态。
 */
@Getter
@RequiredArgsConstructor
public enum AgentRunStatus {

    CREATED("CREATED"),
    RUNNING("RUNNING"),
    WAITING_TOOL("WAITING_TOOL"),
    WAITING_APPROVAL("WAITING_APPROVAL"),
    INTERRUPTED("INTERRUPTED"),
    COMPLETED("COMPLETED"),
    FAILED("FAILED");

    @JsonValue
    private final String code;

}
