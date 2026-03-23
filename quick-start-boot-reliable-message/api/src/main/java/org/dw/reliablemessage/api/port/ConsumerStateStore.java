package org.dw.reliablemessage.api.port;

import java.time.Duration;
import java.util.Optional;

import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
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
     * 兼容旧实现的 claim 删除接口。
     */
    default void deleteConsumerMessageRecord(String id) {
    }

    void saveConsumerWorkRecord(ConsumerWorkRecord record);

    Optional<ConsumerOffsetRecord> findOffset(String topic, int partition, String group);

    void saveOffset(ConsumerOffsetRecord record);
}
