package org.dw.reliablemessage.api.store.model;

import java.time.Instant;

import org.dw.reliablemessage.api.model.ReliableMessageStatus;

/**
 * 发送请求日志。
 */
public record ProducerRequestLogRecord(
        String id,
        String api,
        String node,
        String digest,
        String messageId,
        String sourceMessageId,
        String topic,
        String sourceSystem,
        String sourceHost,
        String type,
        String subtype,
        String messageKey,
        ReliableMessageStatus status,
        String params,
        String code,
        String result,
        Instant requestTime,
        Integer costTimeMs,
        Instant createdAt
) {
}
