package quick.start.boot.mqtt.samples.v3;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.dw.mqtt.v3.api.MqttV3ProtocolSendRequest;
import org.junit.jupiter.api.Test;

class MqttV3SampleProtocolAdapterTest {

    @Test
    void shouldEncodeDefaultAndOverriddenPublishSettings() {
        var adapter = new MqttV3SampleProtocolAdapter();
        var payload = new MqttV3SampleMessage("device", "body");
        var defaults = adapter.encode(MqttV3ProtocolSendRequest.of("sample-v3", payload));
        assertThat(defaults.topic()).isEqualTo(MqttV3SampleProtocolAdapter.UP_TOPIC);
        assertThat(defaults.qos()).isEqualTo(1);
        assertThat(defaults.retained()).isFalse();
        assertThat(new String(defaults.payload(), StandardCharsets.UTF_8)).isEqualTo("device|body");
        var overridden = adapter.encode(new MqttV3ProtocolSendRequest<>("sample-v3", payload, "custom/topic", 2, true));
        assertThat(overridden.topic()).isEqualTo("custom/topic");
        assertThat(overridden.qos()).isEqualTo(2);
        assertThat(overridden.retained()).isTrue();
    }

}
