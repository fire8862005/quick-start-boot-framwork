package quick.start.boot.mqtt.samples.pv5;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.ProtocolMessageHandler;
import org.springframework.stereotype.Component;

/**
 * Paho v5 示例业务处理器。
 * <p>
 * 不做真实业务，只把 payload 和 envelope 一起写入状态仓库，
 * 方便观察 v5 properties 是否已经传入业务处理阶段。
 */
@Component
public class Pv5SampleMessageHandler implements ProtocolMessageHandler<Pv5SampleDeviceUpMessage> {

    private final Pv5SampleStateStore stateStore;

    public Pv5SampleMessageHandler(Pv5SampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @Override
    public Class<Pv5SampleDeviceUpMessage> payloadType() {
        return Pv5SampleDeviceUpMessage.class;
    }

    @Override
    public void handle(Pv5SampleDeviceUpMessage payload, MqttInboundEnvelope envelope) {
        stateStore.recordReceived(payload, envelope);
    }
}
