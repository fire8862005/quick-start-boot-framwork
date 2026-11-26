package org.dw.mqtt.v3.dispatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.mqtt.v3.api.MqttV3BusinessProtocolAdapter;
import org.dw.mqtt.v3.api.MqttV3ProtocolSendRequest;
import org.dw.mqtt.v3.api.MqttV3RawClient;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;
import org.dw.mqtt.v3.model.MqttV3OutboundEnvelope;
import org.dw.mqtt.v3.model.MqttV3PublishResult;
import org.dw.mqtt.v3.model.MqttV3Subscription;
import org.junit.jupiter.api.Test;

class MqttV3ProtocolGatewayTest {

    @Test
    void shouldEncodeBusinessPayloadAndPublishV3Envelope() {
        AtomicReference<MqttV3OutboundEnvelope> published = new AtomicReference<>();
        MqttV3RawClient rawClient = new RecordingRawClient(published);
        MqttV3ProtocolGateway gateway = new MqttV3ProtocolGateway(
                new MqttV3ProtocolAdapterRegistry(List.of(new SampleAdapter())), rawClient);

        gateway.send(MqttV3ProtocolSendRequest.of("sample", "hello"));

        assertThat(published.get().topic()).isEqualTo("sample/topic");
        assertThat(published.get().qos()).isEqualTo(1);
        assertThat(published.get().retained()).isFalse();
    }

    private static final class SampleAdapter implements MqttV3BusinessProtocolAdapter<String> {

        @Override
        public String protocolId() {
            return "sample";
        }

        @Override
        public List<String> inboundTopicPatterns() {
            return List.of("sample/+");
        }

        @Override
        public boolean supports(MqttV3InboundEnvelope envelope) {
            return envelope.topic().startsWith("sample/");
        }

        @Override
        public String decode(MqttV3InboundEnvelope envelope) {
            return new String(envelope.payload());
        }

        @Override
        public MqttV3OutboundEnvelope encode(MqttV3ProtocolSendRequest<String> request) {
            return new MqttV3OutboundEnvelope("sample/topic", request.payload().getBytes(), 1, false);
        }

    }

    private static final class RecordingRawClient implements MqttV3RawClient {

        private final AtomicReference<MqttV3OutboundEnvelope> published;

        private RecordingRawClient(AtomicReference<MqttV3OutboundEnvelope> published) {
            this.published = published;
        }

        @Override
        public void connect() {
        }

        @Override
        public void disconnect() {
        }

        @Override
        public MqttV3PublishResult publish(MqttV3OutboundEnvelope envelope) {
            published.set(envelope);
            return new MqttV3PublishResult(envelope.topic(), envelope.qos(), envelope.retained(), 1);
        }

        @Override
        public MqttV3PublishResult publish(byte[] payload) {
            return publish(new MqttV3OutboundEnvelope("sample/default", payload, 0, false));
        }

        @Override
        public MqttV3PublishResult publish(String topic, byte[] payload) {
            return publish(new MqttV3OutboundEnvelope(topic, payload, 0, false));
        }

        @Override
        public void subscribe(List<MqttV3Subscription> subscriptions) {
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
