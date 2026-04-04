package org.dw.ai.api.model;

import java.time.LocalDateTime;

/**
 * 工作流中断记录。
 */
public record AgentInterrupt(
        String interruptId,
        String runId,
        String nodeId,
        InterruptType type,
        String reason,
        LocalDateTime createdAt) {
}
