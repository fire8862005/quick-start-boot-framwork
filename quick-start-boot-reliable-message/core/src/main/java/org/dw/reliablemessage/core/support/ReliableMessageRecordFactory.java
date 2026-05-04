package org.dw.reliablemessage.core.support;

import java.time.Instant;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageStatus;
import org.dw.reliablemessage.api.store.model.ArchivedMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedStatus;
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
        ProcessingMessageRecord record = new ProcessingMessageRecord(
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
        org.dw.reliablemessage.core.gateway.ReliableMessageSendMetadataHolder.SendMetadata metadata =
                org.dw.reliablemessage.core.gateway.ReliableMessageSendMetadataHolder.get();
        if (metadata == null) {
            return record;
        }
        return record.withCompensationProfile(metadata.readyResendDelay(), metadata.deadAfter(), metadata.maxRetryTimes());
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
                buildConsumerMessageRecordId(
                        message.getDigest(),
                        message.getHeader() == null ? null : message.getHeader().messageId(),
                        topic,
                        partition,
                        groupId,
                        offset
                ),
                message.getDigest(),
                message.getHeader() == null ? "" : message.getHeader().messageId(),
                topic,
                partition,
                groupId,
                offset,
                message.getMessageKey(),
                Instant.now()
        );
    }

    /**
     * 当还拿不到完整的 payload 类型时，基于消息身份字段补一条消费 claim 记录。
     */
    public ConsumerMessageRecord buildRawConsumerMessageRecord(String digest,
                                                               String messageId,
                                                               String topic,
                                                               Integer partition,
                                                               String groupId,
                                                               Long offset,
                                                               String messageKey) {
        return new ConsumerMessageRecord(
                buildConsumerMessageRecordId(digest, messageId, topic, partition, groupId, offset),
                textOrEmpty(digest),
                textOrEmpty(messageId),
                topic,
                partition,
                groupId,
                offset,
                textOrEmpty(messageKey),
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
     * 基于完整消息对象构造停车场记录。
     */
    public ConsumerParkedRecord buildConsumerParkedRecord(ReliableMessage<?> message,
                                                          String claimId,
                                                          String topic,
                                                          Integer partition,
                                                          String groupId,
                                                          Long offset,
                                                          String listenerId,
                                                          String code,
                                                          String result,
                                                          String traceParent,
                String traceState) {
        return new ConsumerParkedRecord(
                buildConsumerParkedRecordId(message.getDigest(),
                        message.getHeader() == null ? null : message.getHeader().messageId(),
                        topic, partition, groupId, offset, listenerId),
                textOrEmpty(claimId),
                textOrEmpty(message.getDigest()),
                message.getHeader() == null ? "" : textOrEmpty(message.getHeader().messageId()),
                topic,
                partition,
                groupId,
                offset,
                textOrEmpty(listenerId),
                textOrEmpty(message.getMessageKey()),
                textOrEmpty(message.getType()),
                textOrEmpty(message.getSubtype()),
                code,
                result,
                digestGenerator.serialize(message),
                textOrEmpty(traceParent),
                textOrEmpty(traceState),
                "",
                null,
                ConsumerParkedStatus.PARKED,
                null,
                Instant.now()
        );
    }

    /**
     * 当解码过程连基础消息结构都拿不到时，退回到原始载荷构造停车记录。
     */
    public ConsumerParkedRecord buildRawConsumerParkedRecord(String topic,
                                                             String claimId,
                                                             Integer partition,
                                                             String groupId,
                                                             Long offset,
                                                             String listenerId,
                                                             String digest,
                                                             String messageId,
                                                             String messageKey,
                                                             String type,
                                                             String subtype,
                                                             String code,
                                                             String result,
                                                             String messageJson,
                                                             String traceParent,
                                                             String traceState) {
        return new ConsumerParkedRecord(
                buildConsumerParkedRecordId(digest, messageId, topic, partition, groupId, offset, listenerId),
                textOrEmpty(claimId),
                textOrEmpty(digest),
                textOrEmpty(messageId),
                topic,
                partition,
                groupId,
                offset,
                textOrEmpty(listenerId),
                textOrEmpty(messageKey),
                textOrEmpty(type),
                textOrEmpty(subtype),
                code,
                result,
                messageJson,
                textOrEmpty(traceParent),
                textOrEmpty(traceState),
                "",
                null,
                ConsumerParkedStatus.PARKED,
                null,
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

    private String buildConsumerParkedRecordId(String digest,
                                               String messageId,
                                               String topic,
                                               Integer partition,
                                               String groupId,
                                               Long offset,
                                               String listenerId) {
        String identity = !textOrEmpty(digest).isBlank()
                ? digest
                : (!textOrEmpty(messageId).isBlank() ? messageId : UniqueIdGeneratorUtil.generateStringId());
        return identity
                + "-" + textOrEmpty(topic)
                + "-" + textOrEmpty(groupId)
                + "-" + (partition == null ? "na" : partition)
                + "-" + (offset == null ? "na" : offset)
                + "-" + textOrEmpty(listenerId);
    }

    private String buildConsumerMessageRecordId(String digest,
                                                String messageId,
                                                String topic,
                                                Integer partition,
                                                String groupId,
                                                Long offset) {
        String identity = !textOrEmpty(digest).isBlank()
                ? digest
                : (!textOrEmpty(messageId).isBlank()
                ? messageId
                : topic + "-" + (partition == null ? "na" : partition) + "-" + (offset == null ? "na" : offset));
        return identity + "-" + textOrEmpty(topic) + "-" + textOrEmpty(groupId);
    }

    private String textOrEmpty(String value) {
        return value == null ? "" : value;
    }
}
