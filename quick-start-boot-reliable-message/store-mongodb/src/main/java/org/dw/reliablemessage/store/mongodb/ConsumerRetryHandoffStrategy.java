package org.dw.reliablemessage.store.mongodb;

import java.util.Optional;

import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryHandoffCommand;

/**
 * Mongo 消费 retry handoff 策略扩展点。
 * <p>
 * core 只依赖 ConsumerStateStore 的 handoff 语义；Mongo 模块内部可以在不改变 core 的前提下，
 * 在可恢复状态机和 Mongo transaction 等实现之间切换。
 */
public interface ConsumerRetryHandoffStrategy {

    /**
     * 完成一次业务失败到应用侧 retry 的交接。
     *
     * @return true 表示当前投递已经进入可恢复 handoff，调用方可以按 RETRY_HANDOFF 语义处理
     */
    boolean handoff(ConsumerRetryHandoffCommand command);

    /**
     * 补齐已经进入 pending 但尚未完全落 retry/block 账本的 handoff。
     */
    default void recoverPendingHandoffs(int limit) {
    }

    /**
     * pending handoff 本身也是阻断态，block 账本尚未落库时从 claim 快照提供阻断记录。
     */
    default Optional<ConsumerBlockRecord> findPendingBlockingRecord(String listenerId,
                                                                    String groupId,
                                                                    String topic,
                                                                    Integer partition) {
        return Optional.empty();
    }
}
