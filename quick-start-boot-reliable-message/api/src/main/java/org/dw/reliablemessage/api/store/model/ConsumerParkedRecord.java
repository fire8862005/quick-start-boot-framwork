package org.dw.reliablemessage.api.store.model;

import java.time.Instant;

/**
 * 消费停车场记录。
 */
public record ConsumerParkedRecord(
        String id,
        String digest,
        String messageId,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String listenerId,
        String messageKey,
        String type,
        String subtype,
        String code,
        String result,
        String messageJson,
        String traceParent,
        String traceState,
        Instant createdAt
) {
}
