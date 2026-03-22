package org.dw.reliablemessage.transport.pulsar.config;

import org.apache.pulsar.client.api.PulsarClient;
import org.dw.reliablemessage.api.gateway.ReliableMessageGateway;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.dw.reliablemessage.pulsar.api.PulsarReliableMessageOperations;
import org.dw.reliablemessage.pulsar.api.hook.PulsarProducerBuilderHook;
import org.dw.reliablemessage.transport.pulsar.DefaultPulsarReliableMessageOperations;
import org.dw.reliablemessage.transport.pulsar.PulsarMessageTransportSender;
import org.dw.reliablemessage.transport.pulsar.PulsarReliableMessageProducerLifecycle;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.pulsar.core.PulsarProducerFactory;

/**
 * Pulsar 生产侧自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(name = "org.springframework.boot.autoconfigure.pulsar.PulsarAutoConfiguration")
@ConditionalOnClass(name = "org.dw.reliablemessage.starter.pulsar.producer.ReliableMessagePulsarProducerStarterMarker")
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PulsarReliableMessageProducerTransportAutoConfiguration {

    @Bean
    @ConditionalOnBean(PulsarProducerFactory.class)
    @ConditionalOnMissingBean
    @SuppressWarnings("unchecked")
    public MessageTransportSender reliablePulsarTransportSender(PulsarProducerFactory<?> producerFactory,
                                                                ReliableMessageDigestGenerator digestGenerator,
                                                                ObjectProvider<PulsarProducerBuilderHook> hooks,
                                                                ReliableMessageTraceContextBridge traceContextBridge) {
        return new PulsarMessageTransportSender((PulsarProducerFactory<String>) producerFactory,
                digestGenerator, hooks.orderedStream().toList(), traceContextBridge);
    }

    @Bean
    @ConditionalOnBean(PulsarClient.class)
    @ConditionalOnMissingBean
    public PulsarReliableMessageProducerLifecycle pulsarReliableMessageProducerLifecycle(PulsarClient pulsarClient) {
        return new PulsarReliableMessageProducerLifecycle(pulsarClient);
    }

    @Bean
    @ConditionalOnBean(ReliableMessageGateway.class)
    @ConditionalOnMissingBean
    public PulsarReliableMessageOperations pulsarReliableMessageOperations(ReliableMessageGateway reliableMessageGateway) {
        return new DefaultPulsarReliableMessageOperations(reliableMessageGateway);
    }
}
