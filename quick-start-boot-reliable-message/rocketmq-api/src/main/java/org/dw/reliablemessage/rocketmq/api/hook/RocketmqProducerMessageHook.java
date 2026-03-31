package org.dw.reliablemessage.rocketmq.api.hook;

import org.apache.rocketmq.common.message.Message;
import org.dw.reliablemessage.api.model.ReliableMessage;

/**
 * RocketMQ producer message Hook。
 */
public interface RocketmqProducerMessageHook {

    /**
     * 自定义即将发送到 RocketMQ 的消息。
     *
     * @param message RocketMQ 消息
     * @param source  框架标准化后的可靠消息
     */
    void customize(Message message, ReliableMessage<?> source);
}
