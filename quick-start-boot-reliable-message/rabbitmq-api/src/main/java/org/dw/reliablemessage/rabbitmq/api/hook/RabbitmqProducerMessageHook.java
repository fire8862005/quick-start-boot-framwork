package org.dw.reliablemessage.rabbitmq.api.hook;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.springframework.amqp.core.Message;

/**
 * RabbitMQ producer message Hook。
 * <p>
 * 用于在框架主链路内补充少量 header / property 级横切能力。
 */
public interface RabbitmqProducerMessageHook {

    /**
     * 自定义即将发送到 RabbitMQ 的消息对象。
     *
     * @param message  已构造好的 AMQP 消息
     * @param source   框架标准化后的可靠消息
     */
    void customize(Message message, ReliableMessage<?> source);
}
