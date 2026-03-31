package org.dw.reliablemessage.rocketmq.api.hook;

import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.dw.reliablemessage.api.listener.ListenerDefinition;

/**
 * RocketMQ consumer Hook。
 */
public interface RocketmqConsumerHook {

    /**
     * 自定义 RocketMQ push consumer。
     *
     * @param consumer   consumer 实例
     * @param definition 监听器定义
     */
    void customize(DefaultMQPushConsumer consumer, ListenerDefinition definition);
}
