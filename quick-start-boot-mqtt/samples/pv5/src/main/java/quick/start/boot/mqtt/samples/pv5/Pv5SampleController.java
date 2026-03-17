package quick.start.boot.mqtt.samples.pv5;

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
 * Paho v5 sample 控制器。
 * <p>
 * 这些接口故意拆成几个独立入口，方便你分步骤观察：
 * - `/protocol/send`：统一协议发送如何回流到入站链路
 * - `/raw/send`：原始 MQTT 消息如何携带 v5 扩展属性
 * - `/raw/send-oversize`：失败链路是否按预期触发
 */
@RestController
@RequestMapping("/sample")
public class Pv5SampleController {

    private final ProtocolGateway protocolGateway;
    private final MqttTransportClient mqttTransportClient;
    private final MqttTransportLifecycle mqttTransportLifecycle;
    private final Pv5SampleStateStore stateStore;

    public Pv5SampleController(ProtocolGateway protocolGateway,
                               MqttTransportClient mqttTransportClient,
                               MqttTransportLifecycle mqttTransportLifecycle,
                               Pv5SampleStateStore stateStore) {
        this.protocolGateway = protocolGateway;
        this.mqttTransportClient = mqttTransportClient;
        this.mqttTransportLifecycle = mqttTransportLifecycle;
        this.stateStore = stateStore;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("sampleName", Pv5SampleConstants.SAMPLE_NAME);
        summary.put("transport", Pv5SampleConstants.TRANSPORT);
        summary.put("protocolVersion", Pv5SampleConstants.PROTOCOL_VERSION);
        summary.put("autoStartup", true);
        summary.put("lifecycleRunning", mqttTransportLifecycle.isRunning());
        summary.put("inboundTopicExample", Pv5SampleConstants.inboundTopic("demo-device"));
        summary.put("receivedCount", stateStore.receivedMessages().size());
        summary.put("failureCount", stateStore.failures().size());
        summary.put("v5Hint", "可以重点观察 received 结果中的 properties，理解 v5 扩展属性如何进入业务链路");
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
        // 统一协议发送会先经过 ProtocolGateway，再由 ProtocolAdapter.encode()
        // 转回 sample 自己订阅的 topic，便于单机直接观察完整回路。
        protocolGateway.send(ProtocolSendRequest.of(
                Pv5SampleConstants.PROTOCOL_ID,
                new Pv5SampleDeviceUpMessage(deviceId, body)));
        return Map.of(
                "message", "统一协议发送已提交，消息会重新回流到 sample 自己的入站订阅主题",
                "topic", Pv5SampleConstants.inboundTopic(deviceId),
                "sentAt", Instant.now().toString());
    }

    @PostMapping("/raw/send")
    public Map<String, Object> sendRaw(@RequestParam String deviceId, @RequestParam String body) {
        requireRunning();
        String topic = Pv5SampleConstants.inboundTopic(deviceId);
        // v5 sample 额外返回 traceId，方便对照入站 properties 中是否已经透传过来。
        String traceId = UUID.randomUUID().toString();
        mqttTransportClient.publish(new MqttOutboundEnvelope(
                topic,
                body.getBytes(StandardCharsets.UTF_8),
                1,
                false,
                Map.of("source", "rawPublish", "traceId", traceId, "sample", Pv5SampleConstants.SAMPLE_NAME)));
        return Map.of("message", "原始 MQTT 报文已发送", "topic", topic, "traceId", traceId);
    }

    @PostMapping("/raw/send-oversize")
    public Map<String, Object> sendOversize(@RequestParam(defaultValue = "demo-device") String deviceId) {
        requireRunning();
        // 故意构造超限负载，验证 max-payload-size 对应的失败事件能否进入 /sample/failures。
        String oversizedBody = "X".repeat(Pv5SampleConstants.MAX_PAYLOAD_SIZE + 32);
        mqttTransportClient.publish(new MqttOutboundEnvelope(
                Pv5SampleConstants.inboundTopic(deviceId),
                oversizedBody.getBytes(StandardCharsets.UTF_8),
                1,
                false,
                Map.of("source", "oversizeDemo", "sample", Pv5SampleConstants.SAMPLE_NAME)));
        return Map.of(
                "message", "超限报文已发送，请稍后查看 /sample/failures",
                "payloadSize", oversizedBody.getBytes(StandardCharsets.UTF_8).length,
                "configuredLimit", Pv5SampleConstants.MAX_PAYLOAD_SIZE);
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
            // 即使当前 sample 默认 auto-startup=true，保留这个保护仍能帮助定位 broker 断开等异常状态。
            throw new IllegalStateException("当前 sample 的 MQTT 生命周期尚未运行，请先调用 /sample/lifecycle/start");
        }
    }
}
