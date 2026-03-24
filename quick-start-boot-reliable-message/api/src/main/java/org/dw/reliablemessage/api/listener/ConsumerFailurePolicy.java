package org.dw.reliablemessage.api.listener;

/**
 * 消费失败后对连续区间 ack 的处理策略。
 */
public enum ConsumerFailurePolicy {

    /**
     * 保持当前严格阻断语义。
     * <p>
     * 同一分区前面存在未解决失败记录时，后续消息不再推进连续区间 ack。
     */
    BLOCK,

    /**
     * 将失败消息写入停车场后，允许后续消息继续推进连续区间 ack。
     * <p>
     * 该策略会削弱同分区严格顺序，只适用于允许失败消息旁路的订阅。
     */
    PARK_AND_ADVANCE
}
