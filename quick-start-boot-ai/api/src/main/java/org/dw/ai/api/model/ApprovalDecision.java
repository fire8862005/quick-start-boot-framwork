package org.dw.ai.api.model;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 审批决策结果。
 */
@Getter
@RequiredArgsConstructor
public enum ApprovalDecision {

    APPROVED("APPROVED"),
    REJECTED("REJECTED");

    @JsonValue
    private final String code;

}
