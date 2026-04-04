package org.dw.ai.web.dto;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 发起运行请求。
 */
public record AgentRunRequest(
        @NotBlank String workflowId,
        @NotBlank String ownerId,
        @NotBlank String sessionId,
        @NotBlank String input,
        Map<String, Object> attributes) {
}
