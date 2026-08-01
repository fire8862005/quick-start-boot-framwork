package quick.start.boot.mqtt.samples.v3;

import org.dw.mqtt.v3.api.MqttV3ProtocolMessageHandler;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;
import org.springframework.stereotype.Component;

/**
 * 消费协议适配器解码后的业务消息。
 */
@Component
public class MqttV3SampleMessageHandler implements MqttV3ProtocolMessageHandler<MqttV3SampleMessage> {

    private final MqttV3SampleState state;

    public MqttV3SampleMessageHandler(MqttV3SampleState state) {
        this.state = state;
    }

    @Override
    public Class<MqttV3SampleMessage> payloadType() {
        return MqttV3SampleMessage.class;
    }

    @Override
    public void handle(MqttV3SampleMessage payload, MqttV3InboundEnvelope envelope) {
        state.record(payload, envelope);
    }

}
