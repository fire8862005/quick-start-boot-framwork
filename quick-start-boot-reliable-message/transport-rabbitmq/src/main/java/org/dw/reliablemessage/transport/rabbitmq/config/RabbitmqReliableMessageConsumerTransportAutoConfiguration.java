package org.dw.reliablemessage.transport.rabbitmq.config;

import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.rabbitmq.api.hook.RabbitmqConsumerContainerHook;
import org.dw.reliablemessage.transport.rabbitmq.RabbitmqMessageTransportConsumerBinder;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * RabbitMQ 消费侧自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(RabbitAutoConfiguration.class)
@ConditionalOnClass(name = "org.dw.reliablemessage.starter.rabbitmq.consumer.ReliableMessageRabbitmqConsumerStarterMarker")
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RabbitmqReliableMessageConsumerTransportAutoConfiguration {

    @Bean
    @ConditionalOnBean(ConnectionFactory.class)
    @ConditionalOnMissingBean
    public MessageTransportConsumerBinder rabbitmqMessageTransportConsumerBinder(
            ConnectionFactory connectionFactory,
            ObjectProvider<RabbitmqConsumerContainerHook> hooks) {
        return new RabbitmqMessageTransportConsumerBinder(connectionFactory, hooks.orderedStream().toList());
    }
}
