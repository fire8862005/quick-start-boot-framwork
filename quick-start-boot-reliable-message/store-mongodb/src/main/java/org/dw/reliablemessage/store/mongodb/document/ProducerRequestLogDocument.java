package org.dw.reliablemessage.store.mongodb.document;

import java.time.Instant;

import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.store.model.ProducerRequestLogRecord;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * MongoDB 发送请求日志文档。
 */
@Document(ReliableMessageCollections.PRODUCER_REQUEST_LOG)
public record ProducerRequestLogDocument(
        @Id String id,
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

    public static ProducerRequestLogDocument fromRecord(ProducerRequestLogRecord record) {
        return new ProducerRequestLogDocument(
                record.id(),
                record.api(),
                record.node(),
                record.digest(),
                record.messageId(),
                record.sourceMessageId(),
                record.topic(),
                record.sourceSystem(),
                record.sourceHost(),
                record.type(),
                record.subtype(),
                record.messageKey(),
                record.status(),
                record.params(),
                record.code(),
                record.result(),
                record.requestTime(),
                record.costTimeMs(),
                record.createdAt()
        );
    }

    public ProducerRequestLogRecord toRecord() {
        return new ProducerRequestLogRecord(
                id,
                api,
                node,
                digest,
                messageId,
                sourceMessageId,
                topic,
                sourceSystem,
                sourceHost,
                type,
                subtype,
                messageKey,
                status,
                params,
                code,
                result,
                requestTime,
                costTimeMs,
                createdAt
        );
    }
}
