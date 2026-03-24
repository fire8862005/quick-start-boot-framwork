package org.dw.reliablemessage.api.observability;

/**
 * 可靠消息观测收集器 SPI。
 */
public interface ReliableMessageObservationCollector {

    ReliableMessageObservationCollector NO_OP = new ReliableMessageObservationCollector() {
    };

    /**
     * 开始一条发送观测。
     *
     * @param context 发送观测上下文
     * @return 观测作用域
     */
    default ReliableMessageObservationHandle startSend(ReliableMessageSendObservationContext context) {
        return ReliableMessageObservationHandle.NO_OP;
    }

    /**
     * 开始一条消费观测。
     *
     * @param context 消费观测上下文
     * @return 观测作用域
     */
    default ReliableMessageObservationHandle startConsume(ReliableMessageConsumeObservationContext context) {
        return ReliableMessageObservationHandle.NO_OP;
    }

    /**
     * 开始一条补偿观测。
     *
     * @param context 补偿观测上下文
     * @return 观测作用域
     */
    default ReliableMessageObservationHandle startCompensation(ReliableMessageCompensationObservationContext context) {
        return ReliableMessageObservationHandle.NO_OP;
    }

    /**
     * 记录一次补偿扫描。
     *
     * @param provider       provider 名称
     * @param candidateCount 本轮候选数量
     */
    default void recordCompensationScan(String provider, int candidateCount) {
    }

    /**
     * 记录一次死信迁移。
     *
     * @param provider provider 名称
     * @param topic    topic
     * @param type     业务类型
     * @param subtype  业务子类型
     */
    default void recordDeadLetter(String provider, String topic, String type, String subtype) {
    }

    /**
     * 记录一次消费停车。
     *
     * @param provider provider 名称
     * @param topic    topic
     * @param type     业务类型
     * @param subtype  业务子类型
     */
    default void recordParked(String provider, String topic, String type, String subtype) {
    }

    /**
     * 记录一次停车消息人工回放成功。
     */
    default void recordParkedReplay(String provider, String topic, String type, String subtype) {
    }

    /**
     * 记录一次停车消息人工回放失败。
     */
    default void recordParkedReplayFail(String provider, String topic, String type, String subtype) {
    }
}
