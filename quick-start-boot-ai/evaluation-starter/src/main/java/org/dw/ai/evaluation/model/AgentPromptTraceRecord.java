package org.dw.ai.evaluation.model;

import java.time.LocalDateTime;

/**
 * Prompt trace 记录。
 */
public record AgentPromptTraceRecord(
        String runId,
        String workflowId,
        String nodeId,
        String systemPrompt,
        int messageCount,
        int toolCount,
        LocalDateTime occurredAt) {
}
