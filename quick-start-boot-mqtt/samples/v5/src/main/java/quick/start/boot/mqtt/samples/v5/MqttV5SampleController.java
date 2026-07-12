package quick.start.boot.mqtt.samples.v5;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.dw.mqtt.v5.api.MqttV5ProtocolSendRequest;
import org.dw.mqtt.v5.api.MqttV5RawClient;
import org.dw.mqtt.v5.dispatch.MqttV5ProtocolGateway;
import org.dw.mqtt.v5.model.MqttV5OutboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5Properties;
import org.dw.mqtt.v5.model.MqttV5PublishResult;
import org.dw.mqtt.v5.model.MqttV5Subscription;
import org.dw.mqtt.v5.model.MqttV5UserProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 展示业务协议入口、RawClient 入口以及 MQTT 5 强类型属性。
 */
@RestController
@RequestMapping("/sample")
public class MqttV5SampleController {
    private final MqttV5ProtocolGateway gateway;
    private final MqttV5RawClient rawClient;
    private final MqttV5SampleState state;

    public MqttV5SampleController(MqttV5ProtocolGateway gateway, MqttV5RawClient rawClient, MqttV5SampleState state) {
        this.gateway = gateway;
        this.rawClient = rawClient;
        this.state = state;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        return Map.of("version", "MQTT 5", "protocolId", MqttV5SampleProtocolAdapter.PROTOCOL_ID,
                "connected", rawClient.isConnected(), "intercepted", state.intercepted());
    }

    @PostMapping("/protocol/send")
    public MqttV5PublishResult protocolSend(@RequestParam String deviceId, @RequestParam String body) {
        MqttV5Properties properties = sampleProperties(deviceId);
        MqttV5ProtocolSendRequest<MqttV5SampleMessage> request = new MqttV5ProtocolSendRequest<>(
                MqttV5SampleProtocolAdapter.PROTOCOL_ID, new MqttV5SampleMessage(deviceId, body),
                null, null, null, properties);
        return gateway.send(request);
    }

    @PostMapping("/raw/publish")
    public MqttV5PublishResult rawPublish(@RequestParam String deviceId, @RequestParam String body) {
        byte[] payload = (deviceId + "|" + body).getBytes(StandardCharsets.UTF_8);
        return rawClient.publish(new MqttV5OutboundEnvelope(MqttV5SampleProtocolAdapter.RAW_TOPIC, payload, 1, false,
                sampleProperties(deviceId)));
    }

    @PostMapping("/raw/subscribe")
    public Map<String, Object> rawSubscribe(@RequestParam(defaultValue = MqttV5SampleProtocolAdapter.RAW_TOPIC) String topic,
                                             @RequestParam(defaultValue = "1") int qos) {
        rawClient.subscribe(List.of(new MqttV5Subscription(topic, qos)));
        return Map.of("topic", topic, "qos", qos);
    }

    @GetMapping("/received")
    public List<MqttV5SampleState.ReceivedMessage> received() {
        return state.received();
    }

    @GetMapping("/failures")
    public List<MqttV5SampleState.FailureMessage> failures() {
        return state.failures();
    }

    private MqttV5Properties sampleProperties(String deviceId) {
        return new MqttV5Properties(
                List.of(new MqttV5UserProperty("deviceId", deviceId), new MqttV5UserProperty("source", "sample-v5")),
                "sample/v5/reply", deviceId.getBytes(StandardCharsets.UTF_8), "text/plain", 1, 60L);
    }
}
