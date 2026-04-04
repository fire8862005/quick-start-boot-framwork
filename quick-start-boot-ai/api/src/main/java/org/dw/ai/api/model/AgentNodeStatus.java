package org.dw.ai.api.model;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 节点执行状态。
 */
@Getter
@RequiredArgsConstructor
public enum AgentNodeStatus {

    PENDING("PENDING"),
    RUNNING("RUNNING"),
    SUCCEEDED("SUCCEEDED"),
    FAILED("FAILED"),
    SKIPPED("SKIPPED"),
    INTERRUPTED("INTERRUPTED");

    @JsonValue
    private final String code;

}
