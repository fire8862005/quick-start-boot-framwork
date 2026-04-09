package org.dw.ai.evaluation.model;

/**
 * 运行评测摘要。
 */
public record AgentEvaluationSummary(
        long totalRuns,
        long completedRuns,
        long failedRuns,
        long interruptedRuns,
        long toolExecutedCount,
        long memoryHitCount,
        long tokenCount,
        long toolCallCount,
        long averageFirstTokenLatencyMillis) {
}
