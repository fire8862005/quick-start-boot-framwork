package org.dw.reliablemessage.pulsar.api.hook;

import org.apache.pulsar.client.api.ProducerBuilder;

/**
 * Pulsar producer builder 设计访问接口。
 */
public interface PulsarProducerBuilderAccess {

    /**
     * 获取原生 Pulsar producer builder。
     *
     * @return 原生 builder
     */
    ProducerBuilder<String> builder();

    /**
     * 获取当前构建中的完整 topic。
     *
     * @return 完整 topic
     */
    String topic();
}
