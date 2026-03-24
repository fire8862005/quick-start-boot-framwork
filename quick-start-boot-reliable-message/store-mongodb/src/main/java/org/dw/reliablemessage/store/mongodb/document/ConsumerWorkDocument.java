package org.dw.reliablemessage.store.mongodb.document;

import java.time.Instant;

import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * MongoDB 消费工作日志文档。
 */
@Document(ReliableMessageCollections.CONSUMER_WORK_LOG)
public record ConsumerWorkDocument(
        @Id String id,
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

    public static ConsumerWorkDocument fromRecord(ConsumerWorkRecord record) {
        return new ConsumerWorkDocument(
                record.id(),
                record.digest(),
                record.messageId(),
                record.topic(),
                record.partition(),
                record.groupId(),
                record.offset(),
                record.type(),
                record.subtype(),
                record.code(),
                record.result(),
                record.messageJson(),
                record.requestTime(),
                record.costTimeMs(),
                record.createdAt()
        );
    }

    public ConsumerWorkRecord toRecord() {
        return new ConsumerWorkRecord(
                id,
                digest,
                messageId,
                topic,
                partition,
                groupId,
                offset,
                type,
                subtype,
                code,
                result,
                messageJson,
                requestTime,
                costTimeMs,
                createdAt
        );
    }
}
