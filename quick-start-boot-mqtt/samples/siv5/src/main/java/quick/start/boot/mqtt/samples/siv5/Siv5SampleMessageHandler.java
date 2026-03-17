package quick.start.boot.mqtt.samples.siv5;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.ProtocolMessageHandler;
import org.springframework.stereotype.Component;

/**
 * Spring Integration v5 示例业务处理器。
 * <p>
 * 这里不引入真实业务逻辑，而是专门把处理结果写入状态仓库，
 * 方便聚焦观察 transport、协议适配和属性透传是否正常。
 */
@Component
public class Siv5SampleMessageHandler implements ProtocolMessageHandler<Siv5SampleDeviceUpMessage> {

    private final Siv5SampleStateStore stateStore;

    public Siv5SampleMessageHandler(Siv5SampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @Override
    public Class<Siv5SampleDeviceUpMessage> payloadType() {
        return Siv5SampleDeviceUpMessage.class;
    }

    @Override
    public void handle(Siv5SampleDeviceUpMessage payload, MqttInboundEnvelope envelope) {
        stateStore.recordReceived(payload, envelope);
    }
}
