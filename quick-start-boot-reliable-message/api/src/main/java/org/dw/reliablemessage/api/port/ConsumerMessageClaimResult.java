package org.dw.reliablemessage.api.port;

/**
 * 消费幂等 claim 的抢占结果。
 */
public enum ConsumerMessageClaimResult {

    /**
     * 当前线程成功拿到本次消费处理权。
     */
    ACQUIRED,

    /**
     * 该消息已经被成功消费完成，本次投递可按重复消息放行。
     */
    ALREADY_CONSUMED,

    /**
     * 该消息已经进入停车场，本次投递不再自动处理，但可按已隔离消息放行提交。
     */
    ALREADY_PARKED,

    /**
     * 该消息仍在处理中或 claim 尚未过期，本次投递不能直接放行。
     */
    IN_PROGRESS

}
