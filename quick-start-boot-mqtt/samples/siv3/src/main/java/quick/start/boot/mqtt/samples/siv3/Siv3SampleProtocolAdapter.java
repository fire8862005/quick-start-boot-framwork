package quick.start.boot.mqtt.samples.siv3;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.ProtocolSendRequest;
import org.dw.mqtt.api.spi.BusinessProtocolAdapter;
import org.springframework.stereotype.Component;

/**
 * Spring Integration v3 示例协议适配器。
 * <p>
 * 该适配器把“设备上报”抽象成统一协议对象，并把统一协议发送重新编码回 sample 自己的上报主题，
 * 便于在没有外部设备的情况下观察完整链路。
 */
@Component
public class Siv3SampleProtocolAdapter implements BusinessProtocolAdapter<Siv3SampleDeviceUpMessage> {

    @Override
    public String protocolId() {
        return Siv3SampleConstants.PROTOCOL_ID;
    }

    @Override
    public Class<Siv3SampleDeviceUpMessage> payloadType() {
        return Siv3SampleDeviceUpMessage.class;
    }

    @Override
    public List<String> inboundTopicPatterns() {
        return List.of(Siv3SampleConstants.TOPIC_PREFIX + "/+/up");
    }

    @Override
    public boolean supports(MqttInboundEnvelope envelope) {
        return envelope.topic().startsWith(Siv3SampleConstants.TOPIC_PREFIX + "/")
                && envelope.topic().endsWith("/up");
    }

    @Override
    public Siv3SampleDeviceUpMessage decode(MqttInboundEnvelope envelope) {
        String body = new String(envelope.payload(), StandardCharsets.UTF_8);
        String[] parts = envelope.topic().split("/");
        // topic 约定为 sample/siv3/{deviceId}/up，因此第 3 段就是设备 ID。
        String deviceId = parts.length >= 3 ? parts[2] : "unknown";
        return new Siv3SampleDeviceUpMessage(deviceId, body);
    }

    @Override
    public MqttOutboundEnvelope encode(ProtocolSendRequest<Siv3SampleDeviceUpMessage> request) {
        // 统一协议发送最终仍写回 sample 的入站主题，这样 HTTP 调用即可触发完整回流。
        return new MqttOutboundEnvelope(
                Siv3SampleConstants.inboundTopic(request.payload().deviceId()),
                request.payload().body().getBytes(StandardCharsets.UTF_8),
                request.qosOverride() == null ? 1 : request.qosOverride(),
                request.retainedOverride() != null && request.retainedOverride(),
                Map.of("source", "protocolGateway", "sample", Siv3SampleConstants.SAMPLE_NAME));
    }
}
