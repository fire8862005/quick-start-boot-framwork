package org.dw.reliablemessage.sample.producer;

import org.dw.reliablemessage.pulsar.api.hook.PulsarProducerBuilderHook;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Pulsar producer Hook 示例配置。
 */
@Configuration
public class PulsarProducerHookConfiguration {

    @Bean
    public PulsarProducerBuilderHook samplePulsarProducerBuilderHook() {
        return access -> access.builder().producerName("reliable-message-pulsar-producer-sample-hook");
    }

}
