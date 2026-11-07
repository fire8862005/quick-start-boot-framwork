package quick.start.boot.mqtt.samples.v5;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.dw.mqtt.v5.api.MqttV5ProtocolSendRequest;
import org.dw.mqtt.v5.model.MqttV5Properties;
import org.junit.jupiter.api.Test;

class MqttV5SampleProtocolAdapterTest {

    @Test
    void shouldEncodeDefaultAndOverriddenPublishSettings() {
        var adapter = new MqttV5SampleProtocolAdapter();
        var payload = new MqttV5SampleMessage("device", "body");
        var defaults = adapter.encode(MqttV5ProtocolSendRequest.of("sample-v5", payload));
        assertThat(defaults.topic()).isEqualTo(MqttV5SampleProtocolAdapter.UP_TOPIC);
        assertThat(defaults.qos()).isEqualTo(1);
        assertThat(defaults.retained()).isFalse();
        assertThat(new String(defaults.payload(), StandardCharsets.UTF_8)).isEqualTo("device|body");
        var metadata = new MqttV5Properties(null, "reply", null, null, null, null);
        var overridden = adapter
            .encode(new MqttV5ProtocolSendRequest<>("sample-v5", payload, "custom/topic", 2, true, metadata));
        assertThat(overridden.topic()).isEqualTo("custom/topic");
        assertThat(overridden.qos()).isEqualTo(2);
        assertThat(overridden.retained()).isTrue();
        assertThat(overridden.properties()).isSameAs(metadata);
    }

}
