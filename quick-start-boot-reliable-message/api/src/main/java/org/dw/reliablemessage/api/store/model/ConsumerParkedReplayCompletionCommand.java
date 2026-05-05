package org.dw.reliablemessage.api.store.model;

import java.time.Instant;

/**
 * 停车场人工回放完成命令。
 * <p>
 * 该命令用于描述“停车记录 + 原消费 claim”一起进入完成态的意图，具体是否通过可恢复 CAS
 * 还是 Mongo transaction 完成，由 store 实现内部策略决定。
 *
 * @param parkedId    停车记录 id
 * @param claimId     原消费 claim id
 * @param replayOwner 当前持有回放租约的实例标识
 * @param completedAt 回放完成时间；为空时由具体策略使用当前时间兜底
 */
public record ConsumerParkedReplayCompletionCommand(
        String parkedId,
        String claimId,
        String replayOwner,
        Instant completedAt
) {
}
