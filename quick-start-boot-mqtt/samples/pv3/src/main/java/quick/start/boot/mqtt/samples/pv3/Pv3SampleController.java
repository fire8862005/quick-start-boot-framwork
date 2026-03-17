package quick.start.boot.mqtt.samples.pv3;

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
 * Paho v3 sample 控制器。
 * <p>
 * 这些接口的设计目标是把框架能力拆成几个可单独观察的入口：
 * - `/protocol/send`：看统一协议发送
 * - `/raw/send`：看原始 MQTT 发送
 * - `/raw/send-oversize`：看失败链路
 * - `/received` / `/failures`：看运行结果
 */
@RestController
@RequestMapping("/sample")
public class Pv3SampleController {

    private final ProtocolGateway protocolGateway;
    private final MqttTransportClient mqttTransportClient;
    private final MqttTransportLifecycle mqttTransportLifecycle;
    private final Pv3SampleStateStore stateStore;

    public Pv3SampleController(ProtocolGateway protocolGateway,
                               MqttTransportClient mqttTransportClient,
                               MqttTransportLifecycle mqttTransportLifecycle,
                               Pv3SampleStateStore stateStore) {
        this.protocolGateway = protocolGateway;
        this.mqttTransportClient = mqttTransportClient;
        this.mqttTransportLifecycle = mqttTransportLifecycle;
        this.stateStore = stateStore;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("sampleName", Pv3SampleConstants.SAMPLE_NAME);
        summary.put("transport", Pv3SampleConstants.TRANSPORT);
        summary.put("protocolVersion", Pv3SampleConstants.PROTOCOL_VERSION);
        summary.put("autoStartup", true);
        summary.put("lifecycleRunning", mqttTransportLifecycle.isRunning());
        summary.put("inboundTopicExample", Pv3SampleConstants.inboundTopic("demo-device"));
        summary.put("receivedCount", stateStore.receivedMessages().size());
        summary.put("failureCount", stateStore.failures().size());
        summary.put("recommendedFlow", "先看 summary，再调 protocol/send，再看 received，最后用 raw/send-oversize 看 failures");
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
        protocolGateway.send(ProtocolSendRequest.of(
                Pv3SampleConstants.PROTOCOL_ID,
                new Pv3SampleDeviceUpMessage(deviceId, body)));
        return Map.of(
                "message", "统一协议发送已提交，消息会重新回流到 sample 自己的入站订阅主题",
                "topic", Pv3SampleConstants.inboundTopic(deviceId),
                "sentAt", Instant.now().toString());
    }

    @PostMapping("/raw/send")
    public Map<String, Object> sendRaw(@RequestParam String deviceId, @RequestParam String body) {
        requireRunning();
        String topic = Pv3SampleConstants.inboundTopic(deviceId);
        mqttTransportClient.publish(new MqttOutboundEnvelope(
                topic,
                body.getBytes(StandardCharsets.UTF_8),
                1,
                false,
                Map.of("source", "rawPublish", "traceId", UUID.randomUUID().toString())));
        return Map.of("message", "原始 MQTT 报文已发送", "topic", topic, "payloadSize", body.getBytes(StandardCharsets.UTF_8).length);
    }

    @PostMapping("/raw/send-oversize")
    public Map<String, Object> sendOversize(@RequestParam(defaultValue = "demo-device") String deviceId) {
        requireRunning();
        String oversizedBody = "X".repeat(Pv3SampleConstants.MAX_PAYLOAD_SIZE + 32);
        mqttTransportClient.publish(new MqttOutboundEnvelope(
                Pv3SampleConstants.inboundTopic(deviceId),
                oversizedBody.getBytes(StandardCharsets.UTF_8),
                1,
                false,
                Map.of("source", "oversizeDemo")));
        return Map.of(
                "message", "超限报文已发送，请稍后查看 /sample/failures",
                "payloadSize", oversizedBody.getBytes(StandardCharsets.UTF_8).length,
                "configuredLimit", Pv3SampleConstants.MAX_PAYLOAD_SIZE);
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
            throw new IllegalStateException("当前 sample 的 MQTT 生命周期尚未运行，请先调用 /sample/lifecycle/start");
        }
    }
}
