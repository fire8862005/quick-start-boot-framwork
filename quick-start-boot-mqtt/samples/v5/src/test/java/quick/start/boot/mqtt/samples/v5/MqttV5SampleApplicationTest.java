package quick.start.boot.mqtt.samples.v5;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.dw.mqtt.v5.api.MqttV5BusinessProtocolAdapter;
import org.dw.mqtt.v5.api.MqttV5InboundInterceptor;
import org.dw.mqtt.v5.api.MqttV5ProtocolMessageHandler;
import org.dw.mqtt.v5.api.MqttV5RawClient;
import org.dw.mqtt.v5.dispatch.MqttV5InboundDispatchService;
import org.dw.mqtt.v5.dispatch.MqttV5ProtocolGateway;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5Properties;
import org.dw.mqtt.v5.model.MqttV5UserProperty;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "spring.mqtt.v5.inbound.auto-startup=false")
class MqttV5SampleApplicationTest {
    @Autowired
    private MqttV5ProtocolGateway gateway;
    @Autowired
    private MqttV5RawClient rawClient;
    @Autowired
    private MqttV5BusinessProtocolAdapter<?> adapter;
    @Autowired
    private MqttV5ProtocolMessageHandler<?> handler;
    @Autowired
    @Qualifier("mqttV5SampleInboundInterceptor")
    private MqttV5InboundInterceptor sampleInboundInterceptor;
    @Autowired
    private MqttV5InboundDispatchService dispatchService;
    @Autowired
    private MqttV5SampleState state;

    @Test
    void shouldLoadCompleteSampleBeans() {
        assertThat(gateway).isNotNull();
        assertThat(rawClient).isNotNull();
        assertThat(adapter).isInstanceOf(MqttV5SampleProtocolAdapter.class);
        assertThat(handler).isInstanceOf(MqttV5SampleMessageHandler.class);
        assertThat(sampleInboundInterceptor).isInstanceOf(MqttV5SampleInboundInterceptor.class);
    }

    @Test
    void shouldDispatchInboundMessageWithV5Properties() {
        int interceptedBefore = state.intercepted();
        MqttV5Properties properties = new MqttV5Properties(
                List.of(new MqttV5UserProperty("traceId", "sample-trace")), "sample/v5/reply",
                "correlation".getBytes(StandardCharsets.UTF_8), "text/plain", 1, 60L);
        dispatchService.dispatch(envelope("device-v5|hello-v5", properties));

        assertThat(state.intercepted()).isEqualTo(interceptedBefore + 1);
        assertThat(state.received()).singleElement().satisfies(message -> {
            assertThat(message.deviceId()).isEqualTo("device-v5");
            assertThat(message.userProperties()).contains(new MqttV5UserProperty("traceId", "sample-trace"));
            assertThat(message.responseTopic()).isEqualTo("sample/v5/reply");
        });
    }

    @Test
    void shouldRecordInboundFailureEvent() {
        dispatchService.dispatch(envelope("invalid-payload", MqttV5Properties.empty()));

        assertThat(state.failures()).singleElement().satisfies(failure -> {
            assertThat(failure.topic()).isEqualTo(MqttV5SampleProtocolAdapter.UP_TOPIC);
            assertThat(failure.code()).isEqualTo("MQTT_V5_PROTOCOL_DECODE_ERROR");
        });
    }

    private MqttV5InboundEnvelope envelope(String payload, MqttV5Properties properties) {
        return new MqttV5InboundEnvelope("sample-test-v5", MqttV5SampleProtocolAdapter.UP_TOPIC,
                payload.getBytes(StandardCharsets.UTF_8), 1, false, 1, Instant.now(), properties);
    }
}
