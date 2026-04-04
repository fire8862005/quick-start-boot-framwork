package org.dw.ai.api.model;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 中断类型。
 */
@Getter
@RequiredArgsConstructor
public enum InterruptType {

    APPROVAL("APPROVAL"),
    MANUAL("MANUAL");

    @JsonValue
    private final String code;

}
