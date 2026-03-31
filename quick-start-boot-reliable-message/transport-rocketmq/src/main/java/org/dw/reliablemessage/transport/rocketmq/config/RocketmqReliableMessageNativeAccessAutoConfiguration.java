package org.dw.reliablemessage.transport.rocketmq.config;

import org.apache.rocketmq.spring.autoconfigure.RocketMQProperties;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.dw.reliablemessage.rocketmq.api.nativeaccess.RocketmqNativeAccess;
import org.dw.reliablemessage.transport.rocketmq.DefaultRocketmqNativeAccess;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.util.ClassUtils;

/**
 * RocketMQ 原生访问器自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(name = "org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration")
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RocketmqReliableMessageNativeAccessAutoConfiguration {

    private static final String PRODUCER_MARKER = "org.dw.reliablemessage.starter.rocketmq.producer.ReliableMessageRocketmqProducerStarterMarker";
    private static final String CONSUMER_MARKER = "org.dw.reliablemessage.starter.rocketmq.consumer.ReliableMessageRocketmqConsumerStarterMarker";

    @Bean
    @ConditionalOnMissingBean
    public RocketmqNativeAccess rocketmqNativeAccess(ObjectProvider<RocketMQTemplate> rocketMQTemplateProvider,
                                                     ObjectProvider<RocketMQProperties> rocketMQPropertiesProvider) {
        ClassLoader classLoader = RocketmqReliableMessageNativeAccessAutoConfiguration.class.getClassLoader();
        boolean producerEnabled = ClassUtils.isPresent(PRODUCER_MARKER, classLoader);
        boolean consumerEnabled = ClassUtils.isPresent(CONSUMER_MARKER, classLoader);
        return new DefaultRocketmqNativeAccess(
                producerEnabled ? rocketMQTemplateProvider.getIfAvailable() : null,
                (producerEnabled || consumerEnabled) ? rocketMQPropertiesProvider.getIfAvailable() : null
        );
    }
}
