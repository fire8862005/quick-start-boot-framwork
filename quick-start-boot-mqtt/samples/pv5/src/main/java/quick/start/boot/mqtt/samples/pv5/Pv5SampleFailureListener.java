package quick.start.boot.mqtt.samples.pv5;

import org.dw.mqtt.dispatch.MqttInboundFailureEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Paho v5 示例失败监听器。
 * <p>
 * 通过它可以把“报文超限”等失败链路直接暴露到 `/sample/failures`，
 * 便于首次接入者理解框架的统一失败事件机制。
 */
@Component
public class Pv5SampleFailureListener {

    private final Pv5SampleStateStore stateStore;

    public Pv5SampleFailureListener(Pv5SampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @EventListener
    public void onFailure(MqttInboundFailureEvent event) {
        stateStore.recordFailure(event);
    }
}
