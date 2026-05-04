package org.dw.reliablemessage.api.store.model;

import java.time.Instant;

/**
 * 消费 ack/offset 跨系统提交账本。
 *
 * <p>用于记录 provider ack 已经成功但框架 offset 尚未成功落库的窗口，
 * 后续 rebalance 或补偿可以以账本为证据恢复到更靠后的安全位置。</p>
 */
public record ConsumerCommitRecord(
        String id,
        String topic,
        Integer partition,
        String groupId,
        Long offset,
        String cursor,
        ConsumerCommitState state,
        Instant createdAt,
        Instant updatedAt,
        Instant ackedAt,
        Instant offsetSavedAt
) {

    public ConsumerCommitRecord {
        state = state == null ? ConsumerCommitState.PENDING : state;
    }
}
