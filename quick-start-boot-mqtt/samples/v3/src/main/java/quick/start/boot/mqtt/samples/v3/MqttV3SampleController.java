package quick.start.boot.mqtt.samples.v3;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.dw.mqtt.v3.api.MqttV3RawClient;
import org.dw.mqtt.v3.dispatch.MqttV3ProtocolGateway;
import org.dw.mqtt.v3.model.MqttV3OutboundEnvelope;
import org.dw.mqtt.v3.model.MqttV3PublishResult;
import org.dw.mqtt.v3.model.MqttV3Subscription;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 同时展示推荐的业务协议入口和高级 RawClient 入口。
 */
@RestController
@RequestMapping("/sample")
public class MqttV3SampleController {
    private final MqttV3ProtocolGateway gateway;
    private final MqttV3RawClient rawClient;
    private final MqttV3SampleState state;

    public MqttV3SampleController(MqttV3ProtocolGateway gateway, MqttV3RawClient rawClient, MqttV3SampleState state) {
        this.gateway = gateway;
        this.rawClient = rawClient;
        this.state = state;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        return Map.of("version", "MQTT 3.1.1", "protocolId", MqttV3SampleProtocolAdapter.PROTOCOL_ID,
                "connected", rawClient.isConnected(), "intercepted", state.intercepted());
    }

    @PostMapping("/protocol/send")
    public MqttV3PublishResult protocolSend(@RequestParam String deviceId, @RequestParam String body) {
        return gateway.send(MqttV3SampleProtocolAdapter.PROTOCOL_ID, new MqttV3SampleMessage(deviceId, body));
    }

    @PostMapping("/raw/publish")
    public MqttV3PublishResult rawPublish(@RequestParam String deviceId, @RequestParam String body) {
        byte[] payload = (deviceId + "|" + body).getBytes(StandardCharsets.UTF_8);
        return rawClient.publish(new MqttV3OutboundEnvelope(MqttV3SampleProtocolAdapter.RAW_TOPIC, payload, 1, false));
    }

    @PostMapping("/raw/subscribe")
    public Map<String, Object> rawSubscribe(@RequestParam(defaultValue = MqttV3SampleProtocolAdapter.RAW_TOPIC) String topic,
                                             @RequestParam(defaultValue = "1") int qos) {
        rawClient.subscribe(List.of(new MqttV3Subscription(topic, qos)));
        return Map.of("topic", topic, "qos", qos);
    }

    @GetMapping("/received")
    public List<MqttV3SampleState.ReceivedMessage> received() {
        return state.received();
    }

    @GetMapping("/failures")
    public List<MqttV3SampleState.FailureMessage> failures() {
        return state.failures();
    }
}
