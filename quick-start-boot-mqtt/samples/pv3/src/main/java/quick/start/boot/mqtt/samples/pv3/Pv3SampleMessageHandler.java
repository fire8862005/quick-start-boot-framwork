package quick.start.boot.mqtt.samples.pv3;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.ProtocolMessageHandler;
import org.springframework.stereotype.Component;

/**
 * 示例业务处理器。
 * <p>
 * 这里不做真实业务，只把解码后的对象和入站上下文存进 `Pv3SampleStateStore`，
 * 方便你通过 HTTP 直接观察：
 * - `BusinessProtocolAdapter.decode()` 产出的业务对象长什么样
 * - 拦截器写入的属性有没有进入处理阶段
 */
@Component
public class Pv3SampleMessageHandler implements ProtocolMessageHandler<Pv3SampleDeviceUpMessage> {

    private final Pv3SampleStateStore stateStore;

    public Pv3SampleMessageHandler(Pv3SampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @Override
    public Class<Pv3SampleDeviceUpMessage> payloadType() {
        return Pv3SampleDeviceUpMessage.class;
    }

    @Override
    public void handle(Pv3SampleDeviceUpMessage payload, MqttInboundEnvelope envelope) {
        stateStore.recordReceived(payload, envelope);
    }
}
