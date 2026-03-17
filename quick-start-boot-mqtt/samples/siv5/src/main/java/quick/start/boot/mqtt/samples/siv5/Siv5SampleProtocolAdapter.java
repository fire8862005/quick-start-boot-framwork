package quick.start.boot.mqtt.samples.siv5;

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
 * Spring Integration v5 示例协议适配器。
 * <p>
 * 这里同时承担两件事：
 * 1. 把 MQTT 入站报文解码成业务对象；
 * 2. 把统一协议发送重新编码回 sample 自己的上报主题，形成可单机验证的回环。
 */
@Component
public class Siv5SampleProtocolAdapter implements BusinessProtocolAdapter<Siv5SampleDeviceUpMessage> {

    @Override
    public String protocolId() {
        return Siv5SampleConstants.PROTOCOL_ID;
    }

    @Override
    public Class<Siv5SampleDeviceUpMessage> payloadType() {
        return Siv5SampleDeviceUpMessage.class;
    }

    @Override
    public List<String> inboundTopicPatterns() {
        return List.of(Siv5SampleConstants.TOPIC_PREFIX + "/+/up");
    }

    @Override
    public boolean supports(MqttInboundEnvelope envelope) {
        return envelope.topic().startsWith(Siv5SampleConstants.TOPIC_PREFIX + "/")
                && envelope.topic().endsWith("/up");
    }

    @Override
    public Siv5SampleDeviceUpMessage decode(MqttInboundEnvelope envelope) {
        String body = new String(envelope.payload(), StandardCharsets.UTF_8);
        String[] parts = envelope.topic().split("/");
        // topic 约定为 sample/siv5/{deviceId}/up，因此第 3 段就是设备 ID。
        String deviceId = parts.length >= 3 ? parts[2] : "unknown";
        return new Siv5SampleDeviceUpMessage(deviceId, body);
    }

    @Override
    public MqttOutboundEnvelope encode(ProtocolSendRequest<Siv5SampleDeviceUpMessage> request) {
        // encode 时同时写入 sample 元数据和 traceId，便于观察 v5 扩展属性是否透传。
        return new MqttOutboundEnvelope(
                Siv5SampleConstants.inboundTopic(request.payload().deviceId()),
                request.payload().body().getBytes(StandardCharsets.UTF_8),
                request.qosOverride() == null ? 1 : request.qosOverride(),
                request.retainedOverride() != null && request.retainedOverride(),
                Map.of(
                        "source", "protocolGateway",
                        "sample", Siv5SampleConstants.SAMPLE_NAME,
                        "traceId", UUID.randomUUID().toString()));
    }
}
