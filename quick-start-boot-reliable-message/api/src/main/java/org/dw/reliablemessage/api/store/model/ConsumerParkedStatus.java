package org.dw.reliablemessage.api.store.model;

/**
 * 消费停车场记录状态。
 */
public enum ConsumerParkedStatus {

    /**
     * 当前消息仍在停车场中，尚未完成人工回放。
     */
    PARKED,

    /**
     * 当前消息已经通过人工回放完成处理。
     */
    REPLAYED

}
