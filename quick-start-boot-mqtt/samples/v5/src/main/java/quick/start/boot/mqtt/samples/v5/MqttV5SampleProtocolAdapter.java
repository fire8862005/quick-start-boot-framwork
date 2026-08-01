package quick.start.boot.mqtt.samples.v5;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.dw.mqtt.v5.api.MqttV5BusinessProtocolAdapter;
import org.dw.mqtt.v5.api.MqttV5ProtocolSendRequest;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5OutboundEnvelope;
import org.springframework.stereotype.Component;

/**
 * 将示例业务对象与 MQTT v5 字节报文互相转换，并保留发送请求携带的 v5 属性。
 */
@Component
public class MqttV5SampleProtocolAdapter implements MqttV5BusinessProtocolAdapter<MqttV5SampleMessage> {

    public static final String PROTOCOL_ID = "sample-v5";

    public static final String UP_TOPIC = "sample/v5/up";

    public static final String RAW_TOPIC = "sample/v5/raw";

    @Override
    public String protocolId() {
        return PROTOCOL_ID;
    }

    @Override
    public List<String> inboundTopicPatterns() {
        return List.of("sample/v5/#");
    }

    @Override
    public boolean supports(MqttV5InboundEnvelope envelope) {
        return envelope.topic().startsWith("sample/v5/");
    }

    @Override
    public MqttV5SampleMessage decode(MqttV5InboundEnvelope envelope) {
        String[] fields = new String(envelope.payload(), StandardCharsets.UTF_8).split("\\|", 2);
        if (fields.length != 2) {
            throw new IllegalArgumentException("示例消息格式必须为 deviceId|body");
        }
        return new MqttV5SampleMessage(fields[0], fields[1]);
    }

    @Override
    public MqttV5OutboundEnvelope encode(MqttV5ProtocolSendRequest<MqttV5SampleMessage> request) {
        String topic = request.topicOverride() == null ? UP_TOPIC : request.topicOverride();
        int qos = request.qosOverride() == null ? 1 : request.qosOverride();
        boolean retained = request.retainedOverride() != null && request.retainedOverride();
        String payload = request.payload().deviceId() + "|" + request.payload().body();
        return new MqttV5OutboundEnvelope(topic, payload.getBytes(StandardCharsets.UTF_8), qos, retained,
                request.properties());
    }

}
