package org.dw.ai.api.model;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 待审批请求。
 */
public record ApprovalRequest(
        String approvalId,
        String runId,
        String workflowId,
        String title,
        String message,
        LocalDateTime createdAt,
        Map<String, Object> metadata) {
}
