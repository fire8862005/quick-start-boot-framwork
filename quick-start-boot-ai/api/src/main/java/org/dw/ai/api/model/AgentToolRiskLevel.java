package org.dw.ai.api.model;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 工具风险级别。
 */
@Getter
@RequiredArgsConstructor
public enum AgentToolRiskLevel {

    LOW("LOW"),
    MEDIUM("MEDIUM"),
    HIGH("HIGH"),
    CRITICAL("CRITICAL");

    @JsonValue
    private final String code;

}
