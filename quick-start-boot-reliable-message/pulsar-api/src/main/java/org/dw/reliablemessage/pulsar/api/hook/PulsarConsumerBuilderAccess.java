package org.dw.reliablemessage.pulsar.api.hook;

import org.apache.pulsar.client.api.ConsumerBuilder;
import org.dw.reliablemessage.api.listener.ListenerDefinition;

/**
 * Pulsar consumer builder 设计访问接口。
 */
public interface PulsarConsumerBuilderAccess {

    /**
     * 获取原生 Pulsar consumer builder。
     *
     * @return 原生 builder
     */
    ConsumerBuilder<String> builder();

    /**
     * 获取框架标准化后的监听器定义。
     *
     * @return 监听器定义
     */
    ListenerDefinition definition();
}
