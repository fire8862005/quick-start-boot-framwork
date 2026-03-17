package quick.start.boot.mqtt.samples.siv3;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.ProtocolMessageHandler;
import org.springframework.stereotype.Component;

/**
 * Spring Integration v3 示例业务处理器。
 * <p>
 * 这里只把解码后的业务对象与入站上下文缓存起来，
 * 便于通过 `/sample/received` 直接回看框架处理结果。
 */
@Component
public class Siv3SampleMessageHandler implements ProtocolMessageHandler<Siv3SampleDeviceUpMessage> {

    private final Siv3SampleStateStore stateStore;

    public Siv3SampleMessageHandler(Siv3SampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @Override
    public Class<Siv3SampleDeviceUpMessage> payloadType() {
        return Siv3SampleDeviceUpMessage.class;
    }

    @Override
    public void handle(Siv3SampleDeviceUpMessage payload, MqttInboundEnvelope envelope) {
        stateStore.recordReceived(payload, envelope);
    }
}
