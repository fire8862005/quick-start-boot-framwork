package org.dw.reliablemessage.transport.kafka;

import java.util.Optional;

import org.dw.reliablemessage.kafka.api.nativeaccess.KafkaNativeAccess;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

/**
 * Kafka 原生访问器默认实现。
 * <p>
 * 这里只负责按 starter 暴露原生对象，不承担任何可靠消息语义包装。
 */
public class DefaultKafkaNativeAccess implements KafkaNativeAccess {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ProducerFactory<String, String> producerFactory;
    private final ConsumerFactory<String, String> consumerFactory;

    public DefaultKafkaNativeAccess(KafkaTemplate<String, String> kafkaTemplate,
                                    ProducerFactory<String, String> producerFactory,
                                    ConsumerFactory<String, String> consumerFactory) {
        this.kafkaTemplate = kafkaTemplate;
        this.producerFactory = producerFactory;
        this.consumerFactory = consumerFactory;
    }

    @Override
    public Optional<KafkaTemplate<String, String>> kafkaTemplate() {
        return Optional.ofNullable(kafkaTemplate);
    }

    @Override
    public Optional<ProducerFactory<String, String>> producerFactory() {
        return Optional.ofNullable(producerFactory);
    }

    @Override
    public Optional<ConsumerFactory<String, String>> consumerFactory() {
        return Optional.ofNullable(consumerFactory);
    }
}
