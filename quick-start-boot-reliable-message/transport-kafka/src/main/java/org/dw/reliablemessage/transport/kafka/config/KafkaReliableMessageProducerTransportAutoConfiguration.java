package org.dw.reliablemessage.transport.kafka.config;

import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.kafka.api.KafkaReliableMessageOperations;
import org.dw.reliablemessage.kafka.api.hook.KafkaProducerRecordHook;
import org.dw.reliablemessage.transport.kafka.DefaultKafkaReliableMessageOperations;
import org.dw.reliablemessage.transport.kafka.KafkaMessageTransportSender;
import org.dw.reliablemessage.transport.kafka.KafkaReliableMessageProducerLifecycle;
import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Kafka 生产侧自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(KafkaAutoConfiguration.class)
@ConditionalOnClass(name = "org.dw.reliablemessage.starter.kafka.producer.ReliableMessageKafkaProducerStarterMarker")
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class KafkaReliableMessageProducerTransportAutoConfiguration {

    @Bean
    @ConditionalOnBean(KafkaTemplate.class)
    @ConditionalOnMissingBean
    public MessageTransportSender reliableKafkaTransportSender(KafkaTemplate<String, String> kafkaTemplate,
                                                               ReliableMessageDigestGenerator digestGenerator,
                                                               ObjectProvider<KafkaProducerRecordHook> hooks,
                                                               ReliableMessageTraceContextBridge traceContextBridge) {
        return new KafkaMessageTransportSender(kafkaTemplate, digestGenerator, hooks.orderedStream().toList(), traceContextBridge);
    }

    @Bean
    @ConditionalOnBean(KafkaTemplate.class)
    @ConditionalOnMissingBean
    public KafkaReliableMessageProducerLifecycle kafkaReliableMessageProducerLifecycle(KafkaTemplate<String, String> kafkaTemplate) {
        return new KafkaReliableMessageProducerLifecycle(kafkaTemplate);
    }

    @Bean
    @ConditionalOnBean(ReliableMessageGateway.class)
    @ConditionalOnMissingBean
    public KafkaReliableMessageOperations kafkaReliableMessageOperations(ReliableMessageGateway reliableMessageGateway) {
        return new DefaultKafkaReliableMessageOperations(reliableMessageGateway);
    }
}
