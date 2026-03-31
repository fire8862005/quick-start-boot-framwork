package org.dw.reliablemessage.autoconfigure;

import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;

/**
 * 任一生产侧 starter family 存在时生效。
 */
public class ReliableMessageProducerStarterCondition extends AnyNestedCondition {

    public ReliableMessageProducerStarterCondition() {
        super(ConfigurationPhase.PARSE_CONFIGURATION);
    }

    @ConditionalOnClass(name = "org.dw.reliablemessage.starter.kafka.producer.ReliableMessageKafkaProducerStarterMarker")
    static class KafkaProducerStarter {
    }

    @ConditionalOnClass(name = "org.dw.reliablemessage.starter.pulsar.producer.ReliableMessagePulsarProducerStarterMarker")
    static class PulsarProducerStarter {
    }

    @ConditionalOnClass(name = "org.dw.reliablemessage.starter.rabbitmq.producer.ReliableMessageRabbitmqProducerStarterMarker")
    static class RabbitmqProducerStarter {
    }

    @ConditionalOnClass(name = "org.dw.reliablemessage.starter.rocketmq.producer.ReliableMessageRocketmqProducerStarterMarker")
    static class RocketmqProducerStarter {
    }
}
