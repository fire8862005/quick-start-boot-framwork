package org.dw.reliablemessage.store.mongodb.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 可靠消息 Mongo 存储配置。
 */
@ConfigurationProperties(prefix = "quick.reliable-message.store.mongodb")
public class MongoReliableMessageStoreProperties {

    /**
     * 消费失败进入应用侧 retry 时，claim / retry task / block ledger 的交接策略。
     */
    private RetryHandoffStrategy retryHandoffStrategy = RetryHandoffStrategy.RECOVERABLE;

    /**
     * 停车场人工回放完成时，parked record / claim 的完成策略。
     */
    private ParkedReplayCompletionStrategy parkedReplayCompletionStrategy = ParkedReplayCompletionStrategy.RECOVERABLE;

    public RetryHandoffStrategy getRetryHandoffStrategy() {
        return retryHandoffStrategy;
    }

    public void setRetryHandoffStrategy(RetryHandoffStrategy retryHandoffStrategy) {
        this.retryHandoffStrategy = retryHandoffStrategy == null
                ? RetryHandoffStrategy.RECOVERABLE
                : retryHandoffStrategy;
    }

    public ParkedReplayCompletionStrategy getParkedReplayCompletionStrategy() {
        return parkedReplayCompletionStrategy;
    }

    public void setParkedReplayCompletionStrategy(ParkedReplayCompletionStrategy parkedReplayCompletionStrategy) {
        this.parkedReplayCompletionStrategy = parkedReplayCompletionStrategy == null
                ? ParkedReplayCompletionStrategy.RECOVERABLE
                : parkedReplayCompletionStrategy;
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
