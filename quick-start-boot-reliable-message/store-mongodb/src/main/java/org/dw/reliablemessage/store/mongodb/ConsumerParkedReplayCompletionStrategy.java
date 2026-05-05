package org.dw.reliablemessage.store.mongodb;

import org.dw.reliablemessage.api.store.model.ConsumerParkedReplayCompletionCommand;

/**
 * Mongo 停车场人工回放完成策略扩展点。
 * <p>
 * core/observability 只依赖 ConsumerStateStore 的完成语义；Mongo 模块内部可以在不改变上层调用的前提下，
 * 在可恢复 CAS 和 Mongo transaction 两种实现之间切换。
 */
public interface ConsumerParkedReplayCompletionStrategy {

    /**
     * 完成一次停车场人工回放后的状态迁移。
     *
     * @return true 表示停车记录与原 claim 均已进入完成态；false 表示当前 owner 或状态已不再匹配
     */
    boolean complete(ConsumerParkedReplayCompletionCommand command);
}
