package org.dw.ai.api.model;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 长期记忆记录。
 */
public record AgentMemoryRecord(
        String id,
        String ownerId,
        String sessionId,
        String content,
        String memoryType,
        int importance,
        LocalDateTime createdAt,
        Map<String, Object> metadata) {
}
