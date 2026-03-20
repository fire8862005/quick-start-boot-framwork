package org.dw.reliablemessage.core.transport;

/**
 * 传输层批量确认接口。
 */
public interface TransportAcknowledgment {

    /**
     * 确认当前批次中的全部已处理消息。
     */
    void acknowledge();

    /**
     * 确认当前批次中到指定索引为止的消息。
     *
     * @param index 批次内索引
     */
    void acknowledge(int index);
}
