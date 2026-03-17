package quick.start.boot.mqtt.samples.siv3;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.dw.mqtt.api.gateway.MqttTransportClient;
import org.dw.mqtt.api.gateway.ProtocolGateway;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.ProtocolSendRequest;
import org.dw.mqtt.dispatch.MqttTransportLifecycle;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Spring Integration v3 sample 控制器。
 * <p>
 * 这组接口除了演示发送和接收，还专门保留了 lifecycle 入口，
 * 方便观察 Spring Integration transport 在手动 start/stop 下的行为。
 */
@RestController
@RequestMapping("/sample")
public class Siv3SampleController {

    private final ProtocolGateway protocolGateway;
    private final MqttTransportClient mqttTransportClient;
    private final MqttTransportLifecycle mqttTransportLifecycle;
    private final Siv3SampleStateStore stateStore;

    public Siv3SampleController(ProtocolGateway protocolGateway,
                                MqttTransportClient mqttTransportClient,
                                MqttTransportLifecycle mqttTransportLifecycle,
                                Siv3SampleStateStore stateStore) {
        this.protocolGateway = protocolGateway;
        this.mqttTransportClient = mqttTransportClient;
        this.mqttTransportLifecycle = mqttTransportLifecycle;
        this.stateStore = stateStore;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("sampleName", Siv3SampleConstants.SAMPLE_NAME);
        summary.put("transport", Siv3SampleConstants.TRANSPORT);
        summary.put("protocolVersion", Siv3SampleConstants.PROTOCOL_VERSION);
        summary.put("autoStartup", false);
        summary.put("lifecycleRunning", mqttTransportLifecycle.isRunning());
        summary.put("inboundTopicExample", Siv3SampleConstants.inboundTopic("demo-device"));
        summary.put("receivedCount", stateStore.receivedMessages().size());
        summary.put("failureCount", stateStore.failures().size());
        summary.put("manualStepHint", "先调用 /sample/lifecycle/start，再调用发送接口");
        return summary;
    }

    @PostMapping("/lifecycle/start")
    public Map<String, Object> startLifecycle() {
        mqttTransportLifecycle.start();
        return Map.of("message", "已手动触发生命周期启动", "running", mqttTransportLifecycle.isRunning());
    }

    @PostMapping("/lifecycle/stop")
    public Map<String, Object> stopLifecycle() {
        mqttTransportLifecycle.stop();
        return Map.of("message", "已手动触发生命周期停止", "running", mqttTransportLifecycle.isRunning());
    }

    @PostMapping("/protocol/send")
    public Map<String, Object> sendViaProtocol(@RequestParam String deviceId, @RequestParam String body) {
        requireRunning();
        // 统一协议发送最终仍会编码到 sample 自己的上报主题，
        // 因此不需要额外设备，也能直接观察解码和处理过程。
        protocolGateway.send(ProtocolSendRequest.of(
                Siv3SampleConstants.PROTOCOL_ID,
                new Siv3SampleDeviceUpMessage(deviceId, body)));
        return Map.of("message", "统一协议发送已提交", "topic", Siv3SampleConstants.inboundTopic(deviceId), "sentAt", Instant.now().toString());
    }

    @PostMapping("/raw/send")
    public Map<String, Object> sendRaw(@RequestParam String deviceId, @RequestParam String body) {
        requireRunning();
        String topic = Siv3SampleConstants.inboundTopic(deviceId);
        mqttTransportClient.publish(new MqttOutboundEnvelope(
                topic,
                body.getBytes(StandardCharsets.UTF_8),
                1,
                false,
                Map.of("source", "rawPublish", "traceId", UUID.randomUUID().toString())));
        return Map.of("message", "原始 MQTT 报文已发送", "topic", topic);
    }

    @PostMapping("/raw/send-oversize")
    public Map<String, Object> sendOversize(@RequestParam(defaultValue = "demo-device") String deviceId) {
        requireRunning();
        // 用超出 max-payload-size 的消息直接触发统一失败链路。
        String oversizedBody = "X".repeat(Siv3SampleConstants.MAX_PAYLOAD_SIZE + 32);
        mqttTransportClient.publish(new MqttOutboundEnvelope(
                Siv3SampleConstants.inboundTopic(deviceId),
                oversizedBody.getBytes(StandardCharsets.UTF_8),
                1,
                false,
                Map.of("source", "oversizeDemo")));
        return Map.of("message", "超限报文已发送，请稍后查看 /sample/failures", "payloadSize", oversizedBody.getBytes(StandardCharsets.UTF_8).length);
    }

    @GetMapping("/received")
    public Object received() {
        return stateStore.receivedMessages();
    }

    @GetMapping("/failures")
    public Object failures() {
        return stateStore.failures();
    }

    @DeleteMapping("/state")
    public Map<String, Object> reset() {
        stateStore.clear();
        return Map.of("message", "已清空 sample 的接收与失败缓存");
    }

    private void requireRunning() {
        if (!mqttTransportLifecycle.isRunning()) {
            // 该 sample 默认 auto-startup=false，所以发送前必须先手动 start。
            throw new IllegalStateException("当前 sample 的 MQTT 生命周期尚未运行，请先调用 /sample/lifecycle/start");
        }
    }
}
