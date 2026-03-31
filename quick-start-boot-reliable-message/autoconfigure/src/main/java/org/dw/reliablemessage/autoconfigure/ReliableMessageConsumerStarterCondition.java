package org.dw.reliablemessage.autoconfigure;

import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;

/**
 * 任一消费侧 starter family 存在时生效。
 */
public class ReliableMessageConsumerStarterCondition extends AnyNestedCondition {

    public ReliableMessageConsumerStarterCondition() {
        super(ConfigurationPhase.PARSE_CONFIGURATION);
    }

    @ConditionalOnClass(name = "org.dw.reliablemessage.starter.kafka.consumer.ReliableMessageKafkaConsumerStarterMarker")
    static class KafkaConsumerStarter {
    }

    @ConditionalOnClass(name = "org.dw.reliablemessage.starter.pulsar.consumer.ReliableMessagePulsarConsumerStarterMarker")
    static class PulsarConsumerStarter {
    }

    @ConditionalOnClass(name = "org.dw.reliablemessage.starter.rabbitmq.consumer.ReliableMessageRabbitmqConsumerStarterMarker")
    static class RabbitmqConsumerStarter {
    }

    @ConditionalOnClass(name = "org.dw.reliablemessage.starter.rocketmq.consumer.ReliableMessageRocketmqConsumerStarterMarker")
    static class RocketmqConsumerStarter {
    }
}
