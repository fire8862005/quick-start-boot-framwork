package quick.start.boot.mqtt.samples.pv3;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.ProtocolSendRequest;
import org.dw.mqtt.api.spi.BusinessProtocolAdapter;
import org.springframework.stereotype.Component;

/**
 * 示例协议适配器。
 * <p>
 * 这里故意把统一发送出口重新编码到 sample 自己订阅的 `.../up` 主题，
 * 这样调用 `/sample/protocol/send` 时，不需要外部设备参与，也能看见消息完整回流到入站处理链路。
 */
@Component
public class Pv3SampleProtocolAdapter implements BusinessProtocolAdapter<Pv3SampleDeviceUpMessage> {

    @Override
    public String protocolId() {
        return Pv3SampleConstants.PROTOCOL_ID;
    }

    @Override
    public Class<Pv3SampleDeviceUpMessage> payloadType() {
        return Pv3SampleDeviceUpMessage.class;
    }

    @Override
    public List<String> inboundTopicPatterns() {
        return List.of(Pv3SampleConstants.TOPIC_PREFIX + "/+/up");
    }

    @Override
    public boolean supports(MqttInboundEnvelope envelope) {
        return envelope.topic().startsWith(Pv3SampleConstants.TOPIC_PREFIX + "/")
                && envelope.topic().endsWith("/up");
    }

    @Override
    public Pv3SampleDeviceUpMessage decode(MqttInboundEnvelope envelope) {
        String body = new String(envelope.payload(), StandardCharsets.UTF_8);
        String[] parts = envelope.topic().split("/");
        String deviceId = parts.length >= 3 ? parts[2] : "unknown";
        return new Pv3SampleDeviceUpMessage(deviceId, body);
    }

    @Override
    public MqttOutboundEnvelope encode(ProtocolSendRequest<Pv3SampleDeviceUpMessage> request) {
        String topic = Pv3SampleConstants.inboundTopic(request.payload().deviceId());
        byte[] payload = request.payload().body().getBytes(StandardCharsets.UTF_8);
        return new MqttOutboundEnvelope(
                topic,
                payload,
                request.qosOverride() == null ? 1 : request.qosOverride(),
                request.retainedOverride() != null && request.retainedOverride(),
                Map.of("source", "protocolGateway", "sample", Pv3SampleConstants.SAMPLE_NAME));
    }
}
