package org.dw.reliablemessage.core.autoconfigure;

/**
 * 生产侧 reliable-message starter 存在条件。
 */
public class ReliableMessageProducerRuntimeCondition extends ReliableMessageRuntimeRoleCondition {

    public ReliableMessageProducerRuntimeCondition() {
        super(
                "META-INF/reliable-message/producer-starter",
                "org.dw.reliablemessage.starter.kafka.producer.ReliableMessageKafkaProducerStarterMarker",
                "org.dw.reliablemessage.starter.pulsar.producer.ReliableMessagePulsarProducerStarterMarker",
                "org.dw.reliablemessage.starter.rabbitmq.producer.ReliableMessageRabbitmqProducerStarterMarker",
                "org.dw.reliablemessage.starter.rocketmq.producer.ReliableMessageRocketmqProducerStarterMarker");
    }
}
