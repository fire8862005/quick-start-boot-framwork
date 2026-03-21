package org.dw.reliablemessage.transport.pulsar.config;

import java.time.Duration;

import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.pulsar.api.hook.PulsarConsumerBuilderHook;
import org.dw.reliablemessage.transport.pulsar.PulsarMessageTransportConsumerBinder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.context.annotation.Bean;
import org.springframework.pulsar.core.PulsarConsumerFactory;

/**
 * Pulsar 消费侧自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(name = "org.springframework.boot.autoconfigure.pulsar.PulsarAutoConfiguration")
@ConditionalOnClass(name = "org.dw.reliablemessage.starter.pulsar.consumer.ReliableMessagePulsarConsumerStarterMarker")
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PulsarReliableMessageConsumerTransportAutoConfiguration {

    @Bean
    @ConditionalOnBean(PulsarConsumerFactory.class)
    @ConditionalOnMissingBean
    @SuppressWarnings("unchecked")
    public MessageTransportConsumerBinder pulsarMessageTransportConsumerBinder(
            PulsarConsumerFactory<?> consumerFactory,
            @Value("${quick.reliable-message.consumer.poll-timeout:100ms}") String pollTimeoutText,
            ObjectProvider<PulsarConsumerBuilderHook> hooks) {
        return new PulsarMessageTransportConsumerBinder(
                (PulsarConsumerFactory<String>) consumerFactory,
                DurationStyle.detectAndParse(pollTimeoutText),
                hooks.orderedStream().toList()
        );
    }

}
