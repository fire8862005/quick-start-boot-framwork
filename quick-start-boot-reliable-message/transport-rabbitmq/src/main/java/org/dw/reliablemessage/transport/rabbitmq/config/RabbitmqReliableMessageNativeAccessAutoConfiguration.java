package org.dw.reliablemessage.transport.rabbitmq.config;

import org.dw.reliablemessage.rabbitmq.api.nativeaccess.RabbitmqNativeAccess;
import org.dw.reliablemessage.transport.rabbitmq.DefaultRabbitmqNativeAccess;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.util.ClassUtils;

/**
 * RabbitMQ 原生访问器自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(RabbitAutoConfiguration.class)
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RabbitmqReliableMessageNativeAccessAutoConfiguration {

    private static final String PRODUCER_MARKER = "org.dw.reliablemessage.starter.rabbitmq.producer.ReliableMessageRabbitmqProducerStarterMarker";
    private static final String CONSUMER_MARKER = "org.dw.reliablemessage.starter.rabbitmq.consumer.ReliableMessageRabbitmqConsumerStarterMarker";

    @Bean
    @ConditionalOnMissingBean
    public RabbitmqNativeAccess rabbitmqNativeAccess(ObjectProvider<RabbitTemplate> rabbitTemplateProvider,
                                                     ObjectProvider<ConnectionFactory> connectionFactoryProvider) {
        ClassLoader classLoader = RabbitmqReliableMessageNativeAccessAutoConfiguration.class.getClassLoader();
        boolean producerEnabled = ClassUtils.isPresent(PRODUCER_MARKER, classLoader);
        boolean consumerEnabled = ClassUtils.isPresent(CONSUMER_MARKER, classLoader);
        return new DefaultRabbitmqNativeAccess(
                producerEnabled ? rabbitTemplateProvider.getIfAvailable() : null,
                (producerEnabled || consumerEnabled) ? connectionFactoryProvider.getIfAvailable() : null
        );
    }
}
