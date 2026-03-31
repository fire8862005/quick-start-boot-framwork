package org.dw.reliablemessage.rabbitmq.api.hook;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;

/**
 * RabbitMQ consumer 容器 Hook。
 */
public interface RabbitmqConsumerContainerHook {

    /**
     * 自定义 RabbitMQ 消费容器。
     *
     * @param container  容器实例
     * @param definition 监听器定义
     */
    void customize(SimpleMessageListenerContainer container, ListenerDefinition definition);
}
