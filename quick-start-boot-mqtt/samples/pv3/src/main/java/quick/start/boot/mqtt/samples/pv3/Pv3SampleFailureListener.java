package quick.start.boot.mqtt.samples.pv3;

import org.dw.mqtt.dispatch.MqttInboundFailureEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 示例失败事件监听器。
 * <p>
 * 当前 sample 通过它把失败链路显式暴露出来：
 * - 你可以调用 `/sample/raw/send-oversize`
 * - 然后再查看 `/sample/failures`
 * - 这样就能直观看到框架默认校验抛出的失败事件
 */
@Component
public class Pv3SampleFailureListener {

    private final Pv3SampleStateStore stateStore;

    public Pv3SampleFailureListener(Pv3SampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @EventListener
    public void onFailure(MqttInboundFailureEvent event) {
        stateStore.recordFailure(event);
    }
}
