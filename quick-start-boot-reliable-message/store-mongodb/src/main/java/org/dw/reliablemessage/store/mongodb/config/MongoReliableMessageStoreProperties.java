package org.dw.reliablemessage.store.mongodb.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 可靠消息 Mongo 存储配置。
 */
@ConfigurationProperties(prefix = "quick.reliable-message.store.mongodb")
public class MongoReliableMessageStoreProperties {

    /**
     * Mongo 多文档状态迁移的一致性模式。
     * <p>
     * 普通用户优先配置该开关即可；下面两个细粒度策略只用于专家场景覆盖。
     */
    private ConsistencyMode consistencyMode = ConsistencyMode.RECOVERABLE;

    /**
     * 消费失败进入应用侧 retry 时，claim / retry task / block ledger 的交接策略。
     */
    private RetryHandoffStrategy retryHandoffStrategy;

    /**
     * 停车场人工回放完成时，parked record / claim 的完成策略。
     */
    private ParkedReplayCompletionStrategy parkedReplayCompletionStrategy;

    public ConsistencyMode getConsistencyMode() {
        return consistencyMode;
    }

    public void setConsistencyMode(ConsistencyMode consistencyMode) {
        this.consistencyMode = consistencyMode == null
                ? ConsistencyMode.RECOVERABLE
                : consistencyMode;
    }

    public RetryHandoffStrategy getRetryHandoffStrategy() {
        if (retryHandoffStrategy != null) {
            return retryHandoffStrategy;
        }
        return consistencyMode == ConsistencyMode.TRANSACTIONAL
                ? RetryHandoffStrategy.TRANSACTIONAL
                : RetryHandoffStrategy.RECOVERABLE;
    }

    public void setRetryHandoffStrategy(RetryHandoffStrategy retryHandoffStrategy) {
        this.retryHandoffStrategy = retryHandoffStrategy;
    }

    public ParkedReplayCompletionStrategy getParkedReplayCompletionStrategy() {
        if (parkedReplayCompletionStrategy != null) {
            return parkedReplayCompletionStrategy;
        }
        return consistencyMode == ConsistencyMode.TRANSACTIONAL
                ? ParkedReplayCompletionStrategy.TRANSACTIONAL
                : ParkedReplayCompletionStrategy.RECOVERABLE;
    }

    public void setParkedReplayCompletionStrategy(ParkedReplayCompletionStrategy parkedReplayCompletionStrategy) {
        this.parkedReplayCompletionStrategy = parkedReplayCompletionStrategy;
    }

    /**
     * Mongo store 默认一致性模式。
     */
    public enum ConsistencyMode {

        /**
         * 默认模式。使用单文档 CAS + 可恢复状态机，不要求 Mongo transaction 能力。
         */
        RECOVERABLE,

        /**
         * 事务模式。相关状态迁移默认使用 Mongo multi-document transaction。
         */
        TRANSACTIONAL
    }

    /**
     * retry handoff 持久化策略。
     */
    public enum RetryHandoffStrategy {

        /**
         * 默认策略。使用单文档 CAS + 可恢复 pending 状态，不要求 Mongo transaction 能力。
         */
        RECOVERABLE,

        /**
         * 使用 Mongo multi-document transaction，要求 Mongo 部署支持事务。
         */
        TRANSACTIONAL
    }

    /**
     * 停车场人工回放完成策略。
     */
    public enum ParkedReplayCompletionStrategy {

        /**
         * 默认策略。使用单文档 CAS 串联完成，不要求 Mongo transaction 能力。
         */
        RECOVERABLE,

        /**
         * 使用 Mongo multi-document transaction，要求 Mongo 部署支持事务。
         */
        TRANSACTIONAL
    }
}
