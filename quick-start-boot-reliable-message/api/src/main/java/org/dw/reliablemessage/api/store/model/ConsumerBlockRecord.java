package org.dw.reliablemessage.api.store.model;

import java.time.Instant;

/**
 * 消费失败转入应用侧 retry 后形成的持久化分区阻断记录。
 */
public record ConsumerBlockRecord(
        String id,
        String claimId,
        String retryId,
        String listenerId,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String messageKey,
        String digest,
        String messageId,
        String failureCode,
        String failureReason,
        ConsumerBlockState state,
        Instant createdAt,
        Instant updatedAt
) {

    public ConsumerBlockRecord {
        state = state == null ? ConsumerBlockState.ACTIVE : state;
    }
}
