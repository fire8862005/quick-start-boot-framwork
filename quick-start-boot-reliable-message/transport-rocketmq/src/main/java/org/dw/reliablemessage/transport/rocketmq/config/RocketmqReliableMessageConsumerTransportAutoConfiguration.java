package org.dw.reliablemessage.transport.rocketmq.config;

import org.apache.rocketmq.spring.autoconfigure.RocketMQProperties;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.rocketmq.api.hook.RocketmqConsumerHook;
import org.dw.reliablemessage.transport.rocketmq.RocketmqMessageTransportConsumerBinder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * RocketMQ 消费侧自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(name = "org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration")
@ConditionalOnClass(name = "org.dw.reliablemessage.starter.rocketmq.consumer.ReliableMessageRocketmqConsumerStarterMarker")
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RocketmqReliableMessageConsumerTransportAutoConfiguration {

    @Bean
    @ConditionalOnBean(RocketMQProperties.class)
    @ConditionalOnMissingBean
    public MessageTransportConsumerBinder rocketmqMessageTransportConsumerBinder(
            RocketMQProperties rocketMQProperties,
            ObjectProvider<RocketmqConsumerHook> hooks) {
        return new RocketmqMessageTransportConsumerBinder(rocketMQProperties, hooks.orderedStream().toList());
    }
}
