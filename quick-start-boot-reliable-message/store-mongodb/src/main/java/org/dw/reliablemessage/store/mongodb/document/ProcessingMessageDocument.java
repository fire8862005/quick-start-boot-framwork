package org.dw.reliablemessage.store.mongodb.document;

import java.time.Duration;
import java.time.Instant;

import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.core.support.ReliableMessageCollections;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * MongoDB processing 日志文档。
 */
@Document(ReliableMessageCollections.PROCESSING_LOG)
@CompoundIndex(name = "idx_rm_processing_status_createdAt", def = "{'status': 1, 'createdAt': 1}")
public record ProcessingMessageDocument(
        @Id String id,
        String businessDigest,
        String messageId,
        Integer version,
        String sourceMessageId,
        String topic,
        Integer partition,
        Long offset,
        String type,
        String subtype,
        String messageKey,
        Integer retryTimes,
        boolean dead,
        ReliableMessageStatus status,
        String state,
        String messageJson,
        String traceParent,
        String traceState,
        Duration readyResendDelay,
        Duration deadAfter,
        Integer maxRetryTimes,
        Instant updatedAt,
        Instant createdAt
) {

    public static ProcessingMessageDocument fromRecord(ProcessingMessageRecord record) {
        return new ProcessingMessageDocument(
                record.id(),
                record.businessDigest(),
                record.messageId(),
                record.version(),
                record.sourceMessageId(),
                record.topic(),
                record.partition(),
                record.offset(),
                record.type(),
                record.subtype(),
                record.messageKey(),
                record.retryTimes(),
                record.dead(),
                record.status(),
                record.state(),
                record.messageJson(),
                record.traceParent(),
                record.traceState(),
                record.readyResendDelay(),
                record.deadAfter(),
                record.maxRetryTimes(),
                record.updatedAt(),
                record.createdAt()
        );
    }

    public ProcessingMessageRecord toRecord() {
        return new ProcessingMessageRecord(
                id,
                businessDigest,
                messageId,
                version,
                sourceMessageId,
                topic,
                partition,
                offset,
                type,
                subtype,
                messageKey,
                retryTimes,
                dead,
                status,
                state,
                messageJson,
                traceParent,
                traceState,
                readyResendDelay,
                deadAfter,
                maxRetryTimes,
                updatedAt,
                createdAt
        );
    }
}
