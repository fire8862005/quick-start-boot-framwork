package org.dw.reliablemessage.api.store.model;

import java.time.Instant;

/**
 * 消费工作日志。
 */
public record ConsumerWorkRecord(
        String id,
        String digest,
        String messageId,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String type,
        String subtype,
        String code,
        String result,
        String messageJson,
        Instant requestTime,
        Integer costTimeMs,
        Instant createdAt
) {
}
