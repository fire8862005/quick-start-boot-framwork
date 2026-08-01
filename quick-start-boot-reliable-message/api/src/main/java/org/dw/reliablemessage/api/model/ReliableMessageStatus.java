package org.dw.reliablemessage.api.model;

/**
 * 可靠消息状态定义。
 */
public enum ReliableMessageStatus {

    /**
     * 已生成，等待发送。
     */
    READY,
    /**
     * 已成功发送到消息队列。
     */
    NORMAL,
    /**
     * 发送失败。
     */
    FAIL,
    /**
     * 补偿重发中。
     */
    COMPENSATE,
    /**
     * 死信状态。
     */
    DEAD

}
