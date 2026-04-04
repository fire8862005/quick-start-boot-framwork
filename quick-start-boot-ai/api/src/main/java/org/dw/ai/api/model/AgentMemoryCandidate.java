package org.dw.ai.api.model;

/**
 * 长期记忆提炼候选。
 */
public record AgentMemoryCandidate(
        String content,
        String memoryType,
        int importance) {
}
