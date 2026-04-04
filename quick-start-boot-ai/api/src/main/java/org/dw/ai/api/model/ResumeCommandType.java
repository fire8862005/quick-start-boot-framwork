package org.dw.ai.api.model;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 恢复命令类型。
 */
@Getter
@RequiredArgsConstructor
public enum ResumeCommandType {

    MANUAL("MANUAL"),
    APPROVAL("APPROVAL");

    @JsonValue
    private final String code;

}
