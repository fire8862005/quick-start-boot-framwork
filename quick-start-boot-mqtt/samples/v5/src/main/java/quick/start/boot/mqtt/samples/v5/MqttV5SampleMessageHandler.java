package quick.start.boot.mqtt.samples.v5;

import org.dw.mqtt.v5.api.MqttV5ProtocolMessageHandler;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;
import org.springframework.stereotype.Component;

/**
 * 消费协议适配器解码后的业务消息。
 */
@Component
public class MqttV5SampleMessageHandler implements MqttV5ProtocolMessageHandler<MqttV5SampleMessage> {

    private final MqttV5SampleState state;

    public MqttV5SampleMessageHandler(MqttV5SampleState state) {
        this.state = state;
    }

    @Override
    public Class<MqttV5SampleMessage> payloadType() {
        return MqttV5SampleMessage.class;
    }

    @Override
    public void handle(MqttV5SampleMessage payload, MqttV5InboundEnvelope envelope) {
        state.record(payload, envelope);
    }

}
