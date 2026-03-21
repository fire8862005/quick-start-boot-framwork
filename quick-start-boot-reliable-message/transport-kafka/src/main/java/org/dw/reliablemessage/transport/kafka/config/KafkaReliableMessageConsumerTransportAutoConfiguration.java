package org.dw.reliablemessage.transport.kafka.config;

import java.time.Duration;

import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.kafka.api.hook.KafkaConsumerContainerHook;
import org.dw.reliablemessage.transport.kafka.KafkaMessageTransportConsumerBinder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.ConsumerFactory;

/**
 * Kafka 消费侧自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(KafkaAutoConfiguration.class)
@ConditionalOnClass(name = "org.dw.reliablemessage.starter.kafka.consumer.ReliableMessageKafkaConsumerStarterMarker")
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class KafkaReliableMessageConsumerTransportAutoConfiguration {

    @Bean
    @ConditionalOnBean(ConsumerFactory.class)
    @ConditionalOnMissingBean
    public MessageTransportConsumerBinder kafkaMessageTransportConsumerBinder(
            ConsumerFactory<String, String> consumerFactory,
            @Value("${quick.reliable-message.consumer.poll-timeout:100ms}") String pollTimeoutText,
            ObjectProvider<KafkaConsumerContainerHook> hooks) {
        return new KafkaMessageTransportConsumerBinder(
                consumerFactory,
                DurationStyle.detectAndParse(pollTimeoutText),
                hooks.orderedStream().toList()
        );
    }

}
