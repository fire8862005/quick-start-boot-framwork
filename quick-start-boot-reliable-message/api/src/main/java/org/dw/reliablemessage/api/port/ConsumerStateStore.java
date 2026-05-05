package org.dw.reliablemessage.api.port;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;
import org.dw.reliablemessage.api.store.model.ConsumerCommitRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryHandoffCommand;
import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;

/**
 * 消费侧状态存储端口。
 */
public interface ConsumerStateStore {

    boolean isConsumed(String digest, String topic, String group);

    /**
     * 原子抢占消费 claim。
     */
    ConsumerMessageClaimResult tryClaimConsumerMessageRecord(ConsumerMessageRecord record, Duration processingTimeout);

    /**
     * 已废弃的旧占位写入接口，可靠消费运行时不再依赖该兼容路径。
     */
    default boolean trySaveConsumerMessageRecord(ConsumerMessageRecord record) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 trySaveConsumerMessageRecord");
    }

    void saveConsumerMessageRecord(ConsumerMessageRecord record);

    /**
     * 业务处理成功后把 claim 标记为已消费完成。
     * <p>
     * 默认实现兼容旧语义：保留原记录即可。
     */
    void markConsumerMessageConsumed(String id);

    /**
     * 业务处理成功后按 claim owner 做条件完成，避免旧处理线程覆盖已被其他实例接管的 claim。
     *
     * @return true 表示当前 owner 仍持有 claim 并完成状态切换
     */
    boolean markConsumerMessageConsumed(String id, String claimOwner);

    /**
     * 业务处理失败后释放或降级本次消费 claim，允许后续重试再次进入处理链路。
     * <p>
     * 默认实现回退到旧的删除语义；自定义实现可改为 FAILED 状态。
     */
    void markConsumerMessageFailed(String id);

    /**
     * 业务处理失败后按 claim owner 做条件失败标记，避免旧处理线程覆盖新 owner 的处理状态。
     *
     * @return true 表示当前 owner 仍持有 claim 并完成状态切换
     */
    boolean markConsumerMessageFailed(String id, String claimOwner);

    /**
     * 业务处理仍在运行时刷新 claim 租约，避免长耗时处理被其他实例误接管。
     *
     * @return true 表示当前 owner 仍持有 PROCESSING claim
     */
    boolean renewConsumerMessageClaim(String id, String claimOwner, Instant renewedAt);

    /**
     * 首次业务失败后，把 retry task、持久化 block 和 claim 等待态切换作为一个可恢复的交接单元完成。
     *
     * @return true 表示三者已经全部成功；false 表示 claim owner 或状态不匹配，调用方不得提交当前 ack
     */
    boolean handoffConsumerMessageToRetry(ConsumerRetryHandoffCommand command);

    /**
     * 首次业务失败后把 claim 切到应用侧重试等待态，避免 MQ redelivery 在框架延迟重试前重复执行业务。
     *
     * @return true 表示当前 owner 仍持有 claim 并完成状态切换
     */
    boolean markConsumerMessageRetryWaiting(String id, String claimOwner, Instant waitingAt);

    /**
     * 判断原消费 claim 是否仍处于应用侧重试等待态。
     * <p>
     * 后台 retry 在真正执行业务前必须先确认该状态，避免 retry task 完成标记失败后，
     * 租约过期又被重新抢占，从而对已经完成或已经停车的消息重复执行业务。
     */
    boolean isConsumerMessageRetryWaiting(String id);

    /**
     * 判断原消费 claim 是否已经进入 RETRY_THEN_BLOCK 耗尽后的持久阻断终态。
     */
    boolean isConsumerMessageRetryExhausted(String id);

    /**
     * 应用侧重试成功后把等待态 claim 标记为已消费。
     *
     * @return true 表示状态从 RETRY_WAITING 成功切换到 CONSUMED
     */
    boolean markConsumerMessageConsumedAfterRetry(String id, Instant completedAt);

    /**
     * 应用侧重试耗尽后把等待态 claim 标记为失败，继续保持 ack 阻断。
     *
     * @return true 表示状态从 RETRY_WAITING 成功切换到 FAILED
     */
    boolean markConsumerMessageFailedAfterRetry(String id, Instant failedAt);

    /**
     * 应用侧重试耗尽后把等待态 claim 标记为停车场状态。
     *
     * @return true 表示状态从 RETRY_WAITING 成功切换到 PARKED
     */
    boolean parkConsumerMessageRecordAfterRetry(String id, ConsumerMessageRecord record, Instant parkedAt);

    /**
     * 把当前消息 claim 切到 PARKED，表示后续自动投递不再继续抢占处理。
     * <p>
     * 默认实现直接抛错，避免订阅打开 PARK_AND_ADVANCE 后出现“已推进 ack，但 claim 仍可继续重试”的语义错配。
     */
    default void parkConsumerMessageRecord(ConsumerMessageRecord record) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 parkConsumerMessageRecord");
    }

    /**
     * 按 claim owner 条件切换 PARKED，避免旧处理线程覆盖已被其他实例接管的 claim。
     *
     * @return true 表示当前 owner 仍持有 claim 并完成 PARKED 状态切换
     */
    boolean parkConsumerMessageRecord(String id, String claimOwner, ConsumerMessageRecord record);

    /**
     * 兼容旧实现的 claim 删除接口。
     */
    void deleteConsumerMessageRecord(String id);

    /**
     * 保存一条消费停车记录。
     * <p>
     * 默认实现直接抛错，避免订阅打开 PARK_AND_ADVANCE 后出现“未落停车记录却仍推进 ack”的假阳性。
     */
    default void saveConsumerParkedRecord(ConsumerParkedRecord record) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 saveConsumerParkedRecord");
    }

    /**
     * 删除一条已经写入但尚未完成 claim 切换的停车记录。
     * <p>
     * 该能力只用于停车流程的失败回滚，避免留下“停车记录已存在，但 claim 仍未进入 PARKED”的脏数据。
     */
    default void deleteConsumerParkedRecord(String parkedId) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 deleteConsumerParkedRecord");
    }

    /**
     * 按 parkedId 查询单条停车记录。
     */
    default Optional<ConsumerParkedRecord> findParkedRecord(String parkedId) {
        return Optional.empty();
    }

    /**
     * 按条件查询停车记录列表。
     */
    default List<ConsumerParkedRecord> findParkedRecords(ConsumerParkedRecordQuery query) {
        return List.of();
    }

    /**
     * 尝试为停车记录获取一次人工回放执行权。
     *
     * @return true 表示当前实例已成功拿到本次回放执行权
     */
    default boolean tryAcquireParkedReplay(String parkedId,
                                           String replayOwner,
                                           Instant replayStartedAt,
                                           Duration replayLockTimeout) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 tryAcquireParkedReplay");
    }

    /**
     * 在人工回放失败后释放本次回放执行权，允许后续再次回放。
     */
    default void releaseParkedReplay(String parkedId, String replayOwner) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 releaseParkedReplay");
    }

    /**
     * 在人工回放仍在执行时续租执行权，避免长回放被其他实例误接管。
     *
     * @return true 表示当前实例仍持有本次回放执行权
     */
    default boolean renewParkedReplay(String parkedId, String replayOwner, Instant replayStartedAt) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 renewParkedReplay");
    }

    /**
     * 把停车记录标记为已回放完成。
     *
     * @return true 表示状态切换成功
     */
    default boolean markParkedRecordReplayed(String parkedId, String replayOwner, Instant replayedAt) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 markParkedRecordReplayed");
    }

    /**
     * 人工回放成功后，按停车记录和 claim 双状态 CAS 完成回放。
     * <p>
     * 该方法必须只允许当前 replay owner 持有的 PARKED 记录，以及仍处于 PARKED 的原 claim 一起进入终态，
     * 避免人工回放覆盖已经重新进入 retry/block/processing 的 claim。
     *
     * @return true 表示 claim 和停车记录都已经完成终态切换
     */
    default boolean completeParkedReplay(String parkedId, String claimId, String replayOwner, Instant replayedAt) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 completeParkedReplay");
    }

    /**
     * 保存或更新一条应用侧重试任务。
     */
    default void saveConsumerRetryRecord(ConsumerRetryRecord record) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 saveConsumerRetryRecord");
    }

    /**
     * 查询已经到期、可执行的应用侧重试任务。
     */
    default List<ConsumerRetryRecord> findDueConsumerRetryRecords(Instant now, int limit) {
        return List.of();
    }

    /**
     * 抢占一条应用侧重试任务，避免多实例重复执行业务。
     */
    default boolean tryAcquireConsumerRetry(String retryId, String owner, Instant now, Duration leaseTimeout) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 tryAcquireConsumerRetry");
    }

    /**
     * 重试任务执行期间续租 owner。
     */
    default boolean renewConsumerRetry(String retryId, String owner, Instant now) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 renewConsumerRetry");
    }

    /**
     * 把重试任务标记为完成。
     */
    default boolean markConsumerRetryCompleted(String retryId, String owner, Instant completedAt) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 markConsumerRetryCompleted");
    }

    /**
     * 当前 owner 执行失败但仍未耗尽时，按 CAS 把重试任务更新回 WAITING。
     */
    boolean rescheduleConsumerRetryRecord(ConsumerRetryRecord record, String owner);

    /**
     * 释放执行失败的重试任务，让它回到 WAITING 等待后续扫描。
     */
    default void releaseConsumerRetry(String retryId, String owner) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 releaseConsumerRetry");
    }

    /**
     * 删除尚未被执行的重试任务，用于首次调度时 claim 切换失败后的补偿清理。
     */
    default void deleteConsumerRetryRecord(String retryId) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 deleteConsumerRetryRecord");
    }

    /**
     * 找不到 listener 时隔离 retry task，避免 WAITING 任务无限被扫描。
     */
    default boolean markConsumerRetryOrphaned(String retryId, String reason, Instant orphanedAt) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 markConsumerRetryOrphaned");
    }

    /**
     * 保存一条应用侧 retry 期间的持久化分区阻断记录。
     */
    default void saveConsumerBlockRecord(ConsumerBlockRecord record) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 saveConsumerBlockRecord");
    }

    /**
     * 查询当前 listener/group/topic/partition 上仍会阻断后续消费推进的最早阻断记录。
     */
    Optional<ConsumerBlockRecord> findBlockingConsumerBlockRecord(String listenerId,
                                                                  String groupId,
                                                                  String topic,
                                                                  Integer partition);

    /**
     * retry 成功或停车后删除阻断记录，让传输层可以恢复后续提交。
     */
    default void deleteConsumerBlockRecord(String blockId) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 deleteConsumerBlockRecord");
    }

    /**
     * RETRY_THEN_BLOCK 耗尽后保留阻断，但把状态标记为耗尽，便于运维识别。
     */
    default boolean markConsumerBlockRetryExhausted(String blockId, Instant exhaustedAt) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 markConsumerBlockRetryExhausted");
    }

    void saveConsumerWorkRecord(ConsumerWorkRecord record);

    Optional<ConsumerOffsetRecord> findOffset(String topic, int partition, String group);

    void saveOffset(ConsumerOffsetRecord record);

    /**
     * 保存消费提交账本，记录本次准备提交到哪个 offset/cursor。
     */
    default void saveConsumerCommitRecord(ConsumerCommitRecord record) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 saveConsumerCommitRecord");
    }

    /**
     * provider ack 成功后把提交账本推进到 ACKED。
     */
    default boolean markConsumerCommitAcked(String commitId, Instant ackedAt) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 markConsumerCommitAcked");
    }

    /**
     * 框架 offset 落库成功后把提交账本推进到 OFFSET_SAVED。
     */
    default boolean markConsumerCommitOffsetSaved(String commitId, Instant offsetSavedAt) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 markConsumerCommitOffsetSaved");
    }

    /**
     * 查询 provider ack 已成功但 offset 尚未完成的提交，用于恢复时选择更靠后的安全位置。
     */
    default Optional<ConsumerCommitRecord> findLatestAckedConsumerCommit(String topic, int partition, String group) {
        return Optional.empty();
    }
}
