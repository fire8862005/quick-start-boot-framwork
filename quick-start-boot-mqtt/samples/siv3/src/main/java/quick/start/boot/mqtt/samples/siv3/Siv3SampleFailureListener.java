package quick.start.boot.mqtt.samples.siv3;

import org.dw.mqtt.dispatch.MqttInboundFailureEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Spring Integration v3 示例失败监听器。
 * <p>
 * 这里专门把统一失败事件转存到状态仓库，方便通过 HTTP 直接查看异常分类和错误码。
 */
@Component
public class Siv3SampleFailureListener {

    private final Siv3SampleStateStore stateStore;

    public Siv3SampleFailureListener(Siv3SampleStateStore stateStore) {
        this.stateStore = stateStore;
    }

    @EventListener
    public void onFailure(MqttInboundFailureEvent event) {
        stateStore.recordFailure(event);
    }
}
