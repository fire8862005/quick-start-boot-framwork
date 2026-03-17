package quick.start.boot.mqtt.samples.pv5;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.ProtocolSendRequest;
import org.dw.mqtt.api.spi.BusinessProtocolAdapter;
import org.springframework.stereotype.Component;

/**
 * Paho v5 示例协议适配器。
 * <p>
 * 相比 v3 sample，这里额外在出站属性里写入了 `traceId`，方便观察 v5 扩展属性的透传效果。
 */
@Component
public class Pv5SampleProtocolAdapter implements BusinessProtocolAdapter<Pv5SampleDeviceUpMessage> {

    @Override
    public String protocolId() {
        return Pv5SampleConstants.PROTOCOL_ID;
    }

    @Override
    public Class<Pv5SampleDeviceUpMessage> payloadType() {
        return Pv5SampleDeviceUpMessage.class;
    }

    @Override
    public List<String> inboundTopicPatterns() {
        return List.of(Pv5SampleConstants.TOPIC_PREFIX + "/+/up");
    }

    @Override
    public boolean supports(MqttInboundEnvelope envelope) {
        return envelope.topic().startsWith(Pv5SampleConstants.TOPIC_PREFIX + "/")
                && envelope.topic().endsWith("/up");
    }

    @Override
    public Pv5SampleDeviceUpMessage decode(MqttInboundEnvelope envelope) {
        String body = new String(envelope.payload(), StandardCharsets.UTF_8);
        String[] parts = envelope.topic().split("/");
        // topic 约定为 sample/pv5/{deviceId}/up，因此第 3 段就是设备 ID。
        String deviceId = parts.length >= 3 ? parts[2] : "unknown";
        return new Pv5SampleDeviceUpMessage(deviceId, body);
    }

    @Override
    public MqttOutboundEnvelope encode(ProtocolSendRequest<Pv5SampleDeviceUpMessage> request) {
        // 统一协议发送时故意编码回 sample 自己的上报主题，
        // 这样不接真实设备也能演示“发送 -> 入站解码 -> 业务处理”的完整链路。
        return new MqttOutboundEnvelope(
                Pv5SampleConstants.inboundTopic(request.payload().deviceId()),
                request.payload().body().getBytes(StandardCharsets.UTF_8),
                request.qosOverride() == null ? 1 : request.qosOverride(),
                request.retainedOverride() != null && request.retainedOverride(),
                Map.of(
                        "source", "protocolGateway",
                        "sample", Pv5SampleConstants.SAMPLE_NAME,
                        "traceId", UUID.randomUUID().toString()));
    }
}
