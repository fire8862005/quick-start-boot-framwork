package org.dw.ai.api.model;

/**
 * 长期记忆查询条件。
 */
public record AgentMemoryQuery(
        String ownerId,
        String sessionId,
        String query,
        int topK) {
}
