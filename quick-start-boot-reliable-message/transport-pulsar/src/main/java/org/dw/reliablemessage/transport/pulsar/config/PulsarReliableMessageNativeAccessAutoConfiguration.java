package org.dw.reliablemessage.transport.pulsar.config;

import org.apache.pulsar.client.api.PulsarClient;
import org.dw.reliablemessage.pulsar.api.nativeaccess.PulsarNativeAccess;
import org.dw.reliablemessage.transport.pulsar.DefaultPulsarNativeAccess;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.pulsar.core.PulsarConsumerFactory;
import org.springframework.pulsar.core.PulsarProducerFactory;
import org.springframework.pulsar.core.PulsarTemplate;
import org.springframework.util.ClassUtils;

/**
 * Pulsar 原生访问器自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(name = "org.springframework.boot.autoconfigure.pulsar.PulsarAutoConfiguration")
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PulsarReliableMessageNativeAccessAutoConfiguration {

    private static final String PRODUCER_MARKER = "org.dw.reliablemessage.starter.pulsar.producer.ReliableMessagePulsarProducerStarterMarker";
    private static final String CONSUMER_MARKER = "org.dw.reliablemessage.starter.pulsar.consumer.ReliableMessagePulsarConsumerStarterMarker";

    @Bean
    @ConditionalOnMissingBean
    @SuppressWarnings("unchecked")
    public PulsarNativeAccess pulsarNativeAccess(ObjectProvider<PulsarTemplate<?>> pulsarTemplateProvider,
                                                 ObjectProvider<PulsarProducerFactory<?>> producerFactoryProvider,
                                                 ObjectProvider<PulsarConsumerFactory<?>> consumerFactoryProvider,
                                                 ObjectProvider<PulsarClient> pulsarClientProvider) {
        ClassLoader classLoader = PulsarReliableMessageNativeAccessAutoConfiguration.class.getClassLoader();
        boolean producerEnabled = ClassUtils.isPresent(PRODUCER_MARKER, classLoader);
        boolean consumerEnabled = ClassUtils.isPresent(CONSUMER_MARKER, classLoader);
        return new DefaultPulsarNativeAccess(
                producerEnabled ? (PulsarTemplate<String>) pulsarTemplateProvider.getIfAvailable() : null,
                producerEnabled ? (PulsarProducerFactory<String>) producerFactoryProvider.getIfAvailable() : null,
                consumerEnabled ? (PulsarConsumerFactory<String>) consumerFactoryProvider.getIfAvailable() : null,
                pulsarClientProvider.getIfAvailable()
        );
    }
}
