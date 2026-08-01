package quick.start.boot.mqtt.samples.v3;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.dw.mqtt.v3.api.MqttV3BusinessProtocolAdapter;
import org.dw.mqtt.v3.api.MqttV3ProtocolSendRequest;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;
import org.dw.mqtt.v3.model.MqttV3OutboundEnvelope;
import org.springframework.stereotype.Component;

/**
 * 将示例业务对象与 MQTT v3 字节报文互相转换。
 */
@Component
public class MqttV3SampleProtocolAdapter implements MqttV3BusinessProtocolAdapter<MqttV3SampleMessage> {

    public static final String PROTOCOL_ID = "sample-v3";

    public static final String UP_TOPIC = "sample/v3/up";

    public static final String RAW_TOPIC = "sample/v3/raw";

    @Override
    public String protocolId() {
        return PROTOCOL_ID;
    }

    @Override
    public List<String> inboundTopicPatterns() {
        return List.of("sample/v3/#");
    }

    @Override
    public boolean supports(MqttV3InboundEnvelope envelope) {
        return envelope.topic().startsWith("sample/v3/");
    }

    @Override
    public MqttV3SampleMessage decode(MqttV3InboundEnvelope envelope) {
        String[] fields = new String(envelope.payload(), StandardCharsets.UTF_8).split("\\|", 2);
        if (fields.length != 2) {
            throw new IllegalArgumentException("示例消息格式必须为 deviceId|body");
        }
        return new MqttV3SampleMessage(fields[0], fields[1]);
    }

    @Override
    public MqttV3OutboundEnvelope encode(MqttV3ProtocolSendRequest<MqttV3SampleMessage> request) {
        String topic = request.topicOverride() == null ? UP_TOPIC : request.topicOverride();
        int qos = request.qosOverride() == null ? 1 : request.qosOverride();
        boolean retained = request.retainedOverride() != null && request.retainedOverride();
        String payload = request.payload().deviceId() + "|" + request.payload().body();
        return new MqttV3OutboundEnvelope(topic, payload.getBytes(StandardCharsets.UTF_8), qos, retained);
    }

}
