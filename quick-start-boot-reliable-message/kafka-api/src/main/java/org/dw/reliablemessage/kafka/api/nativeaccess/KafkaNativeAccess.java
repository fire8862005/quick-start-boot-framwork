package org.dw.reliablemessage.kafka.api.nativeaccess;

import java.util.Optional;

import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

/**
 * Kafka 原生访问器。
 * <p>
 * 这是明确的 native escape hatch：
 * 允许业务直接下钻到 Spring Kafka 原生对象，但不会走可靠消息框架的 digest、日志、补偿和消费编排链路。
 */
public interface KafkaNativeAccess {

    /**
     * 获取原生 KafkaTemplate。
     *
     * @return KafkaTemplate；当前 starter 未暴露时返回空
     */
    Optional<KafkaTemplate<String, String>> kafkaTemplate();

    /**
     * 获取原生 ProducerFactory。
     *
     * @return ProducerFactory；当前 starter 未暴露时返回空
     */
    Optional<ProducerFactory<String, String>> producerFactory();

    /**
     * 获取原生 ConsumerFactory。
     *
     * @return ConsumerFactory；当前 starter 未暴露时返回空
     */
    Optional<ConsumerFactory<String, String>> consumerFactory();
}
