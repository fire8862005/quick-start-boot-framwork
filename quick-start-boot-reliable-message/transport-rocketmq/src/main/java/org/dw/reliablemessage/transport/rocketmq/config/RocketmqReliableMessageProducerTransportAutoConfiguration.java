package org.dw.reliablemessage.transport.rocketmq.config;

import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.rocketmq.api.RocketmqReliableMessageOperations;
import org.dw.reliablemessage.rocketmq.api.hook.RocketmqProducerMessageHook;
import org.dw.reliablemessage.transport.rocketmq.DefaultRocketmqReliableMessageOperations;
import org.dw.reliablemessage.transport.rocketmq.RocketmqMessageTransportSender;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * RocketMQ 生产侧自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(name = "org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration")
@ConditionalOnClass(name = "org.dw.reliablemessage.starter.rocketmq.producer.ReliableMessageRocketmqProducerStarterMarker")
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RocketmqReliableMessageProducerTransportAutoConfiguration {

    @Bean
    @ConditionalOnBean(RocketMQTemplate.class)
    @ConditionalOnMissingBean
    public MessageTransportSender reliableRocketmqTransportSender(RocketMQTemplate rocketMQTemplate,
                                                                  ReliableMessageDigestGenerator digestGenerator,
                                                                  ObjectProvider<RocketmqProducerMessageHook> hooks,
                                                                  ReliableMessageTraceContextBridge traceContextBridge) {
        return new RocketmqMessageTransportSender(rocketMQTemplate, digestGenerator, hooks.orderedStream().toList(), traceContextBridge);
    }

    @Bean
    @ConditionalOnBean(ReliableMessageGateway.class)
    @ConditionalOnMissingBean
    public RocketmqReliableMessageOperations rocketmqReliableMessageOperations(ReliableMessageGateway reliableMessageGateway) {
        return new DefaultRocketmqReliableMessageOperations(reliableMessageGateway);
    }
}
