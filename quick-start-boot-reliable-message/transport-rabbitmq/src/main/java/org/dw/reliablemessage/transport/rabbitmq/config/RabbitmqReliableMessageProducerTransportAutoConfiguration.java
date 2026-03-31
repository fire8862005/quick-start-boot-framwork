package org.dw.reliablemessage.transport.rabbitmq.config;

import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.rabbitmq.api.RabbitmqReliableMessageOperations;
import org.dw.reliablemessage.rabbitmq.api.hook.RabbitmqProducerMessageHook;
import org.dw.reliablemessage.transport.rabbitmq.DefaultRabbitmqReliableMessageOperations;
import org.dw.reliablemessage.transport.rabbitmq.RabbitmqMessageTransportSender;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/**
 * RabbitMQ 生产侧自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(RabbitAutoConfiguration.class)
@ConditionalOnClass(name = "org.dw.reliablemessage.starter.rabbitmq.producer.ReliableMessageRabbitmqProducerStarterMarker")
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RabbitmqReliableMessageProducerTransportAutoConfiguration {

    @Bean
    @ConditionalOnBean(RabbitTemplate.class)
    @ConditionalOnMissingBean
    public MessageTransportSender reliableRabbitmqTransportSender(RabbitTemplate rabbitTemplate,
                                                                  ReliableMessageDigestGenerator digestGenerator,
                                                                  ObjectProvider<RabbitmqProducerMessageHook> hooks,
                                                                  ReliableMessageTraceContextBridge traceContextBridge) {
        return new RabbitmqMessageTransportSender(rabbitTemplate, digestGenerator, hooks.orderedStream().toList(), traceContextBridge);
    }

    @Bean
    @ConditionalOnBean(ReliableMessageGateway.class)
    @ConditionalOnMissingBean
    public RabbitmqReliableMessageOperations rabbitmqReliableMessageOperations(ReliableMessageGateway reliableMessageGateway) {
        return new DefaultRabbitmqReliableMessageOperations(reliableMessageGateway);
    }
}
