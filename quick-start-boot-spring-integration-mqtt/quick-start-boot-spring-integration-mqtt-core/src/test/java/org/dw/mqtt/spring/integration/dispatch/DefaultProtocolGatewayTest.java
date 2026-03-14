package org.dw.mqtt.spring.integration.dispatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.mqtt.spring.integration.api.gateway.MqttTransportClient;
import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.spring.integration.api.model.ProtocolSendRequest;
import org.dw.mqtt.spring.integration.api.model.PublishResult;
import org.dw.mqtt.spring.integration.api.model.SubscriptionSpec;
import org.dw.mqtt.spring.integration.api.spi.BusinessProtocolAdapter;
import org.dw.mqtt.spring.integration.config.SpringIntegrationMqttProperties;
import org.junit.jupiter.api.Test;

class DefaultProtocolGatewayTest {

    @Test
    void shouldEncodeViaAdapterAndDelegatePublish() {
        AtomicReference<MqttOutboundEnvelope> publishedEnvelope = new AtomicReference<>();
        DefaultProtocolGateway gateway = new DefaultProtocolGateway(
                new ProtocolAdapterRegistry(List.of(new SampleAdapter()), new SpringIntegrationMqttProperties()),
                new TestTransportClient(publishedEnvelope));

        PublishResult result = gateway.send(new ProtocolSendRequest<>(
                "sample",
                "payload",
                null,
                null,
                null,
                Map.of("traceId", "trace-1")));

        assertThat(publishedEnvelope.get().topic()).isEqualTo("demo/out");
        assertThat(new String(publishedEnvelope.get().payload())).isEqualTo("payload");
        assertThat(result.topic()).isEqualTo("demo/out");
    }

    private static final class SampleAdapter implements BusinessProtocolAdapter<String> {

        @Override
        public String protocolId() {
            return "sample";
        }

        @Override
        public Class<String> payloadType() {
            return String.class;
        }

        @Override
        public boolean supports(MqttInboundEnvelope envelope) {
            return false;
        }

        @Override
        public String decode(MqttInboundEnvelope envelope) {
            return "";
        }

        @Override
        public MqttOutboundEnvelope encode(ProtocolSendRequest<String> request) {
            return new MqttOutboundEnvelope("demo/out", request.payload().getBytes(), 1, false, request.attributes());
        }
    }

    private static final class TestTransportClient implements MqttTransportClient {

        private final AtomicReference<MqttOutboundEnvelope> publishedEnvelope;

        private TestTransportClient(AtomicReference<MqttOutboundEnvelope> publishedEnvelope) {
            this.publishedEnvelope = publishedEnvelope;
        }

        @Override
        public void connect() {
        }

        @Override
        public void disconnect() {
        }

        @Override
        public PublishResult publish(MqttOutboundEnvelope envelope) {
            publishedEnvelope.set(envelope);
            return new PublishResult(envelope.topic(), envelope.qos(), envelope.retained(), 1, envelope.properties());
        }

        @Override
        public void subscribe(java.util.Collection<SubscriptionSpec> subscriptions) {
        }

        @Override
        public void unsubscribe(String topic) {
        }

        @Override
        public boolean isConnected() {
            return true;
        }
    }
}
