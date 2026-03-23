package org.dw.reliablemessage.core.support;

import java.time.Instant;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.store.model.ArchivedMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.api.store.model.DeadMessageRecord;
import org.dw.reliablemessage.api.store.model.ProcessingMessageRecord;
import org.dw.reliablemessage.api.store.model.ProducerRequestLogRecord;

import quick.start.boot.core.utils.UniqueIdGeneratorUtil;

/**
 * 可靠消息日志对象工厂。
 */
public class ReliableMessageRecordFactory {

    private final ReliableMessageDigestGenerator digestGenerator;

    public ReliableMessageRecordFactory(ReliableMessageDigestGenerator digestGenerator) {
        this.digestGenerator = digestGenerator;
    }

    public ProducerRequestLogRecord buildAcceptedRequestLog(ReliableMessage<?> message, String api, Instant requestTime,
                                                            int costTimeMs, String params) {
        return new ProducerRequestLogRecord(
                UniqueIdGeneratorUtil.generateStringId(),
                api,
                message.getHeader().sourceHost(),
                message.getDigest(),
                message.getHeader().messageId(),
                message.getHeader().sourceMessageId(),
                message.getTopic(),
                message.getHeader().sourceSystem(),
                message.getHeader().sourceHost(),
                message.getType(),
                message.getSubtype(),
                message.getMessageKey(),
                message.getStatus(),
                params,
                "0",
                "消息已受理",
                requestTime,
                costTimeMs,
                Instant.now()
        );
    }

    public ProducerRequestLogRecord buildFailedRequestLog(ReliableMessage<?> message, String api, Instant requestTime,
                                                          int costTimeMs, String params, String result) {
        return new ProducerRequestLogRecord(
                UniqueIdGeneratorUtil.generateStringId(),
                api,
                message.getHeader().sourceHost(),
                message.getDigest(),
                message.getHeader().messageId(),
                message.getHeader().sourceMessageId(),
                message.getTopic(),
                message.getHeader().sourceSystem(),
                message.getHeader().sourceHost(),
                message.getType(),
                message.getSubtype(),
                message.getMessageKey(),
                ReliableMessageStatus.FAIL,
                params,
                "reliable-message.send",
                result,
                requestTime,
                costTimeMs,
                Instant.now()
        );
    }

    public ProcessingMessageRecord buildProcessingRecord(ReliableMessage<?> message) {
        return new ProcessingMessageRecord(
                message.getDigest(),
                message.getBusinessDigest(),
                message.getHeader().messageId(),
                0,
                message.getHeader().sourceMessageId(),
                message.getTopic(),
                null,
                null,
                message.getType(),
                message.getSubtype(),
                message.getMessageKey(),
                0,
                false,
                message.getStatus(),
                ProcessingMessageRecord.STATE_DISPATCHING,
                digestGenerator.serialize(message),
                null,
                null,
                Instant.now(),
                message.getHeader().createdAt()
        );
    }

    public ArchivedMessageRecord buildArchivedRecord(ProcessingMessageRecord processingRecord) {
        return new ArchivedMessageRecord(
                processingRecord.id(),
                processingRecord.businessDigest(),
                processingRecord.messageId(),
                processingRecord.sourceMessageId(),
                processingRecord.topic(),
                processingRecord.partition(),
                processingRecord.offset(),
                null,
                processingRecord.type(),
                processingRecord.subtype(),
                processingRecord.messageKey(),
                false,
                ReliableMessageStatus.NORMAL,
                processingRecord.messageJson(),
                Instant.now(),
                processingRecord.createdAt()
        );
    }

    public DeadMessageRecord buildDeadRecord(ProcessingMessageRecord processingRecord) {
        return new DeadMessageRecord(
                processingRecord.id(),
                processingRecord.businessDigest(),
                processingRecord.messageId(),
                processingRecord.sourceMessageId(),
                processingRecord.topic(),
                processingRecord.partition(),
                processingRecord.offset(),
                null,
                processingRecord.type(),
                processingRecord.subtype(),
                processingRecord.messageKey(),
                true,
                ReliableMessageStatus.DEAD,
                processingRecord.messageJson(),
                Instant.now(),
                processingRecord.createdAt()
        );
    }

    public ConsumerMessageRecord buildConsumerMessageRecord(ReliableMessage<?> message, String topic,
                                                            Integer partition, String groupId, Long offset) {
        return new ConsumerMessageRecord(
                message.getDigest() + "-" + topic + "-" + groupId,
                message.getDigest(),
                message.getHeader().messageId(),
                topic,
                partition,
                groupId,
                offset,
                message.getMessageKey(),
                Instant.now()
        );
    }

    public ConsumerWorkRecord buildConsumerWorkRecord(ReliableMessage<?> message, String topic, Integer partition,
                                                      String groupId, Long offset, Instant requestTime,
                                                      int costTimeMs, String code, String result) {
        return new ConsumerWorkRecord(
                message.getDigest() + "-" + topic + "-" + partition + "-" + groupId,
                message.getDigest(),
                message.getHeader().messageId(),
                topic,
                partition,
                groupId,
                offset,
                message.getType(),
                message.getSubtype(),
                code,
                result,
                digestGenerator.serialize(message),
                requestTime,
                costTimeMs,
                Instant.now()
        );
    }

    /**
     * 反序列化失败时没有完整消息对象，只能基于原始载荷补一条兜底工作日志。
     */
    public ConsumerWorkRecord buildRawConsumerWorkRecord(String topic,
                                                         Integer partition,
                                                         String groupId,
                                                         Long offset,
                                                         Instant requestTime,
                                                         int costTimeMs,
                                                         String code,
                                                         String result,
                                                         String messageJson) {
        return new ConsumerWorkRecord(
                UniqueIdGeneratorUtil.generateStringId(),
                "",
                "",
                topic,
                partition,
                groupId,
                offset,
                "",
                "",
                code,
                result,
                messageJson,
                requestTime,
                costTimeMs,
                Instant.now()
        );
    }

    public ConsumerOffsetRecord buildConsumerOffsetRecord(String topic, int partition, String groupId, long offset) {
        return buildConsumerOffsetRecord(topic, partition, groupId, offset, null);
    }

    public ConsumerOffsetRecord buildConsumerOffsetRecord(String topic,
                                                          int partition,
                                                          String groupId,
                                                          Long offset,
                                                          String cursor) {
        String id = topic + "-" + partition + "-" + groupId;
        Instant now = Instant.now();
        return new ConsumerOffsetRecord(id, topic, partition, groupId, offset, cursor, now, now);
    }
}
