package org.dw.reliablemessage.api.store.model;

import java.time.Instant;
import java.time.Duration;

import org.dw.reliablemessage.api.model.ReliableMessageStatus;

/**
 * 处理中消息记录。
 */
public record ProcessingMessageRecord(
        String id,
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

    public ProcessingMessageRecord(String id,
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
                                   Instant updatedAt,
                                   Instant createdAt) {
        this(id, businessDigest, messageId, version, sourceMessageId, topic, partition, offset, type, subtype,
                messageKey, retryTimes, dead, status, state, messageJson, traceParent, traceState,
                null, null, null, updatedAt, createdAt);
    }

    /**
     * 正在执行首发或重发中的记录状态。
     */
    public static final String STATE_DISPATCHING = "DISPATCHING";
    /**
     * 等待补偿扫描处理的记录状态。
     */
    public static final String STATE_WAITING_COMPENSATION = "WAITING_COMPENSATION";
    /**
     * 已完成归档或死亡迁移的终态状态。
     */
    public static final String STATE_TERMINAL = "TERMINAL";

    public boolean isDispatching() {
        return STATE_DISPATCHING.equals(state);
    }

    public ProcessingMessageRecord withStatus(ReliableMessageStatus newStatus) {
        return new ProcessingMessageRecord(id, businessDigest, messageId, version, sourceMessageId, topic, partition, offset, type, subtype,
                messageKey, retryTimes, dead, newStatus, state, messageJson, traceParent, traceState,
                readyResendDelay, deadAfter, maxRetryTimes, Instant.now(), createdAt);
    }

    /**
     * 发送成功后收口为终态。
     * 这里允许 offset 为空，兼容 Pulsar 一类没有 Kafka offset 语义的传输层实现。
     */
    public ProcessingMessageRecord withSendSuccess(Integer newPartition, Long newOffset) {
        return new ProcessingMessageRecord(id, businessDigest, messageId, version, sourceMessageId, topic, newPartition, newOffset, type, subtype,
                messageKey, retryTimes, dead, ReliableMessageStatus.NORMAL, STATE_TERMINAL, messageJson, traceParent, traceState,
                readyResendDelay, deadAfter, maxRetryTimes, Instant.now(), createdAt);
    }

    public ProcessingMessageRecord withRetryStatus(int nextRetryTimes) {
        return new ProcessingMessageRecord(id, businessDigest, messageId, version, sourceMessageId, topic, partition, offset, type, subtype,
                messageKey, nextRetryTimes, dead, ReliableMessageStatus.COMPENSATE, STATE_DISPATCHING, messageJson, traceParent, traceState,
                readyResendDelay, deadAfter, maxRetryTimes, Instant.now(), createdAt);
    }

    public ProcessingMessageRecord touchDispatching() {
        return new ProcessingMessageRecord(id, businessDigest, messageId, version, sourceMessageId, topic, partition, offset, type, subtype,
                messageKey, retryTimes, dead, status, state, messageJson, traceParent, traceState,
                readyResendDelay, deadAfter, maxRetryTimes, Instant.now(), createdAt);
    }

    public ProcessingMessageRecord markFailed() {
        return new ProcessingMessageRecord(id, businessDigest, messageId, version, sourceMessageId, topic, partition, offset, type, subtype,
                messageKey, retryTimes, dead, ReliableMessageStatus.FAIL, STATE_WAITING_COMPENSATION, messageJson, traceParent, traceState,
                readyResendDelay, deadAfter, maxRetryTimes, Instant.now(), createdAt);
    }

    public ProcessingMessageRecord markDead() {
        return new ProcessingMessageRecord(id, businessDigest, messageId, version, sourceMessageId, topic, partition, offset, type, subtype,
                messageKey, retryTimes, true, ReliableMessageStatus.DEAD, STATE_TERMINAL, messageJson, traceParent, traceState,
                readyResendDelay, deadAfter, maxRetryTimes, Instant.now(), createdAt);
    }

    public ProcessingMessageRecord withTraceContext(String newTraceParent, String newTraceState) {
        return new ProcessingMessageRecord(id, businessDigest, messageId, version, sourceMessageId, topic, partition, offset, type, subtype,
                messageKey, retryTimes, dead, status, state, messageJson, newTraceParent, newTraceState,
                readyResendDelay, deadAfter, maxRetryTimes, Instant.now(), createdAt);
    }

    /**
     * 固化发送当时的补偿参数，避免后续修改全局或 publisher 配置后改变历史消息的补偿边界。
     */
    public ProcessingMessageRecord withCompensationProfile(Duration newReadyResendDelay,
                                                           Duration newDeadAfter,
                                                           Integer newMaxRetryTimes) {
        return new ProcessingMessageRecord(id, businessDigest, messageId, version, sourceMessageId, topic, partition, offset, type, subtype,
                messageKey, retryTimes, dead, status, state, messageJson, traceParent, traceState,
                newReadyResendDelay, newDeadAfter, newMaxRetryTimes, Instant.now(), createdAt);
    }
}
