package quick.start.boot.mqtt.samples.v3;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.dw.mqtt.v3.api.MqttV3BusinessProtocolAdapter;
import org.dw.mqtt.v3.api.MqttV3InboundInterceptor;
import org.dw.mqtt.v3.api.MqttV3ProtocolMessageHandler;
import org.dw.mqtt.v3.api.MqttV3RawClient;
import org.dw.mqtt.v3.dispatch.MqttV3InboundDispatchService;
import org.dw.mqtt.v3.dispatch.MqttV3ProtocolGateway;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "spring.mqtt.v3.inbound.auto-startup=false")
class MqttV3SampleApplicationTest {

    @Autowired
    private MqttV3ProtocolGateway gateway;

    @Autowired
    private MqttV3RawClient rawClient;

    @Autowired
    private MqttV3BusinessProtocolAdapter<?> adapter;

    @Autowired
    private MqttV3ProtocolMessageHandler<?> handler;

    @Autowired
    @Qualifier("mqttV3SampleInboundInterceptor")
    private MqttV3InboundInterceptor sampleInboundInterceptor;

    @Autowired
    private MqttV3InboundDispatchService dispatchService;

    @Autowired
    private MqttV3SampleState state;

    @Test
    void shouldLoadCompleteSampleBeans() {
        assertThat(gateway).isNotNull();
        assertThat(rawClient).isNotNull();
        assertThat(adapter).isInstanceOf(MqttV3SampleProtocolAdapter.class);
        assertThat(handler).isInstanceOf(MqttV3SampleMessageHandler.class);
        assertThat(sampleInboundInterceptor).isInstanceOf(MqttV3SampleInboundInterceptor.class);
    }

    @Test
    void shouldDispatchInboundMessageThroughCompleteChain() {
        int interceptedBefore = state.intercepted();
        dispatchService.dispatch(envelope("device-v3|hello-v3"));

        assertThat(state.intercepted()).isEqualTo(interceptedBefore + 1);
        assertThat(state.received()).singleElement().satisfies(message -> {
            assertThat(message.deviceId()).isEqualTo("device-v3");
            assertThat(message.body()).isEqualTo("hello-v3");
            assertThat(message.topic()).isEqualTo(MqttV3SampleProtocolAdapter.UP_TOPIC);
        });
    }

    @Test
    void shouldRecordInboundFailureEvent() {
        dispatchService.dispatch(envelope("invalid-payload"));

        assertThat(state.failures()).singleElement().satisfies(failure -> {
            assertThat(failure.topic()).isEqualTo(MqttV3SampleProtocolAdapter.UP_TOPIC);
            assertThat(failure.code()).isEqualTo("MQTT_V3_PROTOCOL_DECODE_ERROR");
        });
    }

    private MqttV3InboundEnvelope envelope(String payload) {
        return new MqttV3InboundEnvelope("sample-test-v3", MqttV3SampleProtocolAdapter.UP_TOPIC,
                payload.getBytes(StandardCharsets.UTF_8), 1, false, 1, Instant.now());
    }

}
