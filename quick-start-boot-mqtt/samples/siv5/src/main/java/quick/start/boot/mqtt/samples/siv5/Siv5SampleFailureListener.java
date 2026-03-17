package quick.start.boot.mqtt.samples.siv5;

import org.dw.mqtt.dispatch.MqttInboundFailureEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Spring Integration v5 示例失败监听器。
 * <p>
 * 通过这个监听器，`/sample/raw/send-oversize` 之类的失败场景可以被显式记录下来，
 * 不需要翻日志也能看见框架抛出的统一失败事件。
 */
@Component
public class Siv5SampleFailureListener {

    private final Siv5SampleStateStore stateStore;

    public Siv5SampleFailureListener(Siv5SampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @EventListener
    public void onFailure(MqttInboundFailureEvent event) {
        stateStore.recordFailure(event);
    }
}
