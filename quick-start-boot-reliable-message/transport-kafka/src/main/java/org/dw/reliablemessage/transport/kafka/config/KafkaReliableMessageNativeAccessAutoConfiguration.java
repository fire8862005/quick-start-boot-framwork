package org.dw.reliablemessage.transport.kafka.config;

import org.dw.reliablemessage.kafka.api.nativeaccess.KafkaNativeAccess;
import org.dw.reliablemessage.transport.kafka.DefaultKafkaNativeAccess;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.util.ClassUtils;

/**
 * Kafka 原生访问器自动装配。
 */
@AutoConfiguration
@AutoConfigureAfter(KafkaAutoConfiguration.class)
@ConditionalOnProperty(prefix = "quick.reliable-message", name = "enabled", havingValue = "true", matchIfMissing = true)
public class KafkaReliableMessageNativeAccessAutoConfiguration {

    private static final String PRODUCER_MARKER = "org.dw.reliablemessage.starter.kafka.producer.ReliableMessageKafkaProducerStarterMarker";
    private static final String CONSUMER_MARKER = "org.dw.reliablemessage.starter.kafka.consumer.ReliableMessageKafkaConsumerStarterMarker";

    @Bean
    @ConditionalOnMissingBean
    public KafkaNativeAccess kafkaNativeAccess(ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
                                               ObjectProvider<ProducerFactory<String, String>> producerFactoryProvider,
                                               ObjectProvider<ConsumerFactory<String, String>> consumerFactoryProvider) {
        ClassLoader classLoader = KafkaReliableMessageNativeAccessAutoConfiguration.class.getClassLoader();
        boolean producerEnabled = ClassUtils.isPresent(PRODUCER_MARKER, classLoader);
        boolean consumerEnabled = ClassUtils.isPresent(CONSUMER_MARKER, classLoader);
        return new DefaultKafkaNativeAccess(
                producerEnabled ? kafkaTemplateProvider.getIfAvailable() : null,
                producerEnabled ? producerFactoryProvider.getIfAvailable() : null,
                consumerEnabled ? consumerFactoryProvider.getIfAvailable() : null
        );
    }
}
