package org.dw.reliablemessage.transport.pulsar;

import java.util.Optional;

import org.apache.pulsar.client.api.PulsarClient;
import org.dw.reliablemessage.pulsar.api.nativeaccess.PulsarNativeAccess;
import org.springframework.pulsar.core.PulsarConsumerFactory;
import org.springframework.pulsar.core.PulsarProducerFactory;
import org.springframework.pulsar.core.PulsarTemplate;

/**
 * Pulsar 原生访问器默认实现。
 */
public class DefaultPulsarNativeAccess implements PulsarNativeAccess {

    private final PulsarTemplate<String> pulsarTemplate;
    private final PulsarProducerFactory<String> producerFactory;
    private final PulsarConsumerFactory<String> consumerFactory;
    private final PulsarClient pulsarClient;

    public DefaultPulsarNativeAccess(PulsarTemplate<String> pulsarTemplate,
                                     PulsarProducerFactory<String> producerFactory,
                                     PulsarConsumerFactory<String> consumerFactory,
                                     PulsarClient pulsarClient) {
        this.pulsarTemplate = pulsarTemplate;
        this.producerFactory = producerFactory;
        this.consumerFactory = consumerFactory;
        this.pulsarClient = pulsarClient;
    }

    @Override
    public Optional<PulsarTemplate<String>> pulsarTemplate() {
        return Optional.ofNullable(pulsarTemplate);
    }

    @Override
    public Optional<PulsarProducerFactory<String>> producerFactory() {
        return Optional.ofNullable(producerFactory);
    }

    @Override
    public Optional<PulsarConsumerFactory<String>> consumerFactory() {
        return Optional.ofNullable(consumerFactory);
    }

    @Override
    public Optional<PulsarClient> pulsarClient() {
        return Optional.ofNullable(pulsarClient);
    }
}
