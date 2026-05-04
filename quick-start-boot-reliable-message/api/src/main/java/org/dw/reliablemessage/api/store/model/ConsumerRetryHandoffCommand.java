package org.dw.reliablemessage.api.store.model;

import java.time.Instant;

/**
 * 消费失败进入应用侧 retry 的原子交接命令。
 *
 * <p>该命令要求存储层在同一个正确性边界内完成三件事：保存 retry task、保存分区 block、
 * 并把当前 PROCESSING claim 按 owner CAS 切到可恢复 handoff 状态。任一步不能确认成功时，调用方都不能提交当前 ack。</p>
 *
 * @param claimId     原消费 claim id
 * @param claimOwner  当前处理线程持有的 claim owner
 * @param retryRecord 待保存的 retry task
 * @param blockRecord retry 期间用于阻断同分区后续派发与提交的 block 记录
 * @param handoffAt   交接发生时间
 */
public record ConsumerRetryHandoffCommand(
        String claimId,
        String claimOwner,
        ConsumerRetryRecord retryRecord,
        ConsumerBlockRecord blockRecord,
        Instant handoffAt
) {
}
