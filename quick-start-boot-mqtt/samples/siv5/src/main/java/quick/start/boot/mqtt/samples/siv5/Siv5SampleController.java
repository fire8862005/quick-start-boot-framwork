package quick.start.boot.mqtt.samples.siv5;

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
 * Spring Integration v5 sample 控制器。
 * <p>
 * 这里同时演示了手动生命周期控制和 v5 属性透传，
 * 适合用来对比 Paho v5 与 Spring Integration v5 的接入体验差异。
 */
@RestController
@RequestMapping("/sample")
public class Siv5SampleController {

    private final ProtocolGateway protocolGateway;
    private final MqttTransportClient mqttTransportClient;
    private final MqttTransportLifecycle mqttTransportLifecycle;
    private final Siv5SampleStateStore stateStore;

    public Siv5SampleController(ProtocolGateway protocolGateway,
                                MqttTransportClient mqttTransportClient,
                                MqttTransportLifecycle mqttTransportLifecycle,
                                Siv5SampleStateStore stateStore) {
        this.protocolGateway = protocolGateway;
        this.mqttTransportClient = mqttTransportClient;
        this.mqttTransportLifecycle = mqttTransportLifecycle;
        this.stateStore = stateStore;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("sampleName", Siv5SampleConstants.SAMPLE_NAME);
        summary.put("transport", Siv5SampleConstants.TRANSPORT);
        summary.put("protocolVersion", Siv5SampleConstants.PROTOCOL_VERSION);
        summary.put("autoStartup", false);
        summary.put("lifecycleRunning", mqttTransportLifecycle.isRunning());
        summary.put("inboundTopicExample", Siv5SampleConstants.inboundTopic("demo-device"));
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
        // 统一协议发送会被重新编码到 sample 的入站主题，从而在单机演示里形成“自发自收”闭环。
        protocolGateway.send(ProtocolSendRequest.of(
                Siv5SampleConstants.PROTOCOL_ID,
                new Siv5SampleDeviceUpMessage(deviceId, body)));
        return Map.of("message", "统一协议发送已提交", "topic", Siv5SampleConstants.inboundTopic(deviceId), "sentAt", Instant.now().toString());
    }

    @PostMapping("/raw/send")
    public Map<String, Object> sendRaw(@RequestParam String deviceId, @RequestParam String body) {
        requireRunning();
        String topic = Siv5SampleConstants.inboundTopic(deviceId);
        // traceId 作为最容易观察的扩展属性之一，可在 received 结果中检查是否透传成功。
        mqttTransportClient.publish(new MqttOutboundEnvelope(
                topic,
                body.getBytes(StandardCharsets.UTF_8),
                1,
                false,
                Map.of("source", "rawPublish", "traceId", UUID.randomUUID().toString(), "sample", Siv5SampleConstants.SAMPLE_NAME)));
        return Map.of("message", "原始 MQTT 报文已发送", "topic", topic);
    }

    @PostMapping("/raw/send-oversize")
    public Map<String, Object> sendOversize(@RequestParam(defaultValue = "demo-device") String deviceId) {
        requireRunning();
        // 直接构造超限负载，验证失败事件和缓存是否按预期工作。
        String oversizedBody = "X".repeat(Siv5SampleConstants.MAX_PAYLOAD_SIZE + 32);
        mqttTransportClient.publish(new MqttOutboundEnvelope(
                Siv5SampleConstants.inboundTopic(deviceId),
                oversizedBody.getBytes(StandardCharsets.UTF_8),
                1,
                false,
                Map.of("source", "oversizeDemo", "sample", Siv5SampleConstants.SAMPLE_NAME)));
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
            // Spring Integration v5 sample 默认关闭 auto-startup，必须先显式启动生命周期。
            throw new IllegalStateException("当前 sample 的 MQTT 生命周期尚未运行，请先调用 /sample/lifecycle/start");
        }
    }
}
