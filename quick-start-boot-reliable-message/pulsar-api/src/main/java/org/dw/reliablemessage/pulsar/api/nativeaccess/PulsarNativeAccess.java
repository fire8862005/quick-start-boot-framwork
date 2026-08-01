package org.dw.reliablemessage.pulsar.api.nativeaccess;

import java.util.Optional;

import org.apache.pulsar.client.api.PulsarClient;
import org.springframework.pulsar.core.PulsarConsumerFactory;
import org.springframework.pulsar.core.PulsarProducerFactory;
import org.springframework.pulsar.core.PulsarTemplate;

/**
 * Pulsar 原生访问器。
 * <p>
 * 这是明确的 native escape hatch： 允许业务直接下钻到 Spring Pulsar / Pulsar Client 原生对象，但不会走可靠消息框架的
 * digest、日志、补偿和消费编排链路。
 */
public interface PulsarNativeAccess {

    Optional<PulsarTemplate<String>> pulsarTemplate();

    Optional<PulsarProducerFactory<String>> producerFactory();

    Optional<PulsarConsumerFactory<String>> consumerFactory();

    Optional<PulsarClient> pulsarClient();

}
