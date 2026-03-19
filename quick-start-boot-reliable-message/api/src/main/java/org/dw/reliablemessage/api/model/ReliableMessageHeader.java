package org.dw.reliablemessage.api.model;

import java.io.Serializable;
import java.time.Instant;

/**
 * 可靠消息头。
 */
public record ReliableMessageHeader(
        String messageId,
        String sourceMessageId,
        String sourceSystem,
        String sourceHost,
        Instant createdAt
) implements Serializable {
}
