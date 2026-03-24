package org.dw.reliablemessage.api.store.model;

/**
 * 消费幂等记录状态。
 */
public enum ConsumerMessageState {

    /**
     * 当前消息已经被某个线程抢占，仍在处理过程中。
     */
    PROCESSING,

    /**
     * 当前消息已经成功处理完成，可直接视为重复消费。
     */
    CONSUMED,

    /**
     * 上一次处理已经失败，后续投递允许重新抢占处理。
     */
    FAILED,

    /**
     * 当前消息已经被旁路隔离到停车场，后续投递不再自动重试，等待人工回放。
     */
    PARKED;

    public static ConsumerMessageState from(String value) {
        if (value == null || value.isBlank()) {
            return PROCESSING;
        }
        return ConsumerMessageState.valueOf(value.trim().toUpperCase());
    }
}
