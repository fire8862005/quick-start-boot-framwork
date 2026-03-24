package org.dw.reliablemessage.api.port;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;

/**
 * 消费侧状态存储端口。
 */
public interface ConsumerStateStore {

    boolean isConsumed(String digest, String topic, String group);

    /**
     * 原子抢占消费 claim。
     *
     * <p>
     * 默认实现兼容旧接口：写入成功视为抢占成功；写入失败一律按“已经消费完成”处理。
     * 自定义实现若需要区分“处理中”和“已消费”，应覆盖该方法。
     */
    default ConsumerMessageClaimResult tryClaimConsumerMessageRecord(ConsumerMessageRecord record, Duration processingTimeout) {
        return trySaveConsumerMessageRecord(record)
                ? ConsumerMessageClaimResult.ACQUIRED
                : ConsumerMessageClaimResult.ALREADY_CONSUMED;
    }

    /**
     * 兼容旧实现的占位写入接口。
     */
    default boolean trySaveConsumerMessageRecord(ConsumerMessageRecord record) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 trySaveConsumerMessageRecord");
    }

    default void saveConsumerMessageRecord(ConsumerMessageRecord record) {
    }

    /**
     * 业务处理成功后把 claim 标记为已消费完成。
     * <p>
     * 默认实现兼容旧语义：保留原记录即可。
     */
    default void markConsumerMessageConsumed(String id) {
    }

    /**
     * 业务处理失败后释放或降级本次消费 claim，允许后续重试再次进入处理链路。
     * <p>
     * 默认实现回退到旧的删除语义；自定义实现可改为 FAILED 状态。
     */
    default void markConsumerMessageFailed(String id) {
        deleteConsumerMessageRecord(id);
    }

    /**
     * 把当前消息 claim 切到 PARKED，表示后续自动投递不再继续抢占处理。
     * <p>
     * 默认实现直接抛错，避免订阅打开 PARK_AND_ADVANCE 后出现“已推进 ack，但 claim 仍可继续重试”的语义错配。
     */
    default void parkConsumerMessageRecord(ConsumerMessageRecord record) {
        throw new UnsupportedOperationException("当前 ConsumerStateStore 未实现 parkConsumerMessageRecord");
    }

    /**
     * 兼容旧实现的 claim 删除接口。
     */
    default void deleteConsumerMessageRecord(String id) {
    }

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

    void saveConsumerWorkRecord(ConsumerWorkRecord record);

    Optional<ConsumerOffsetRecord> findOffset(String topic, int partition, String group);

    void saveOffset(ConsumerOffsetRecord record);
}
