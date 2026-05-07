package org.dw.reliablemessage.core.autoconfigure;

/**
 * 消费侧 reliable-message starter 存在条件。
 */
public class ReliableMessageConsumerRuntimeCondition extends ReliableMessageRuntimeRoleCondition {

    public ReliableMessageConsumerRuntimeCondition() {
        super(
                "META-INF/reliable-message/consumer-starter",
                "org.dw.reliablemessage.starter.kafka.consumer.ReliableMessageKafkaConsumerStarterMarker",
                "org.dw.reliablemessage.starter.pulsar.consumer.ReliableMessagePulsarConsumerStarterMarker",
                "org.dw.reliablemessage.starter.rabbitmq.consumer.ReliableMessageRabbitmqConsumerStarterMarker",
                "org.dw.reliablemessage.starter.rocketmq.consumer.ReliableMessageRocketmqConsumerStarterMarker");
    }
}
