package quick.start.boot.mqtt.samples.v3;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.dw.mqtt.v3.dispatch.MqttV3InboundFailureEvent;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 保存示例运行结果，方便通过 HTTP 接口观察入站处理和失败事件。
 */
@Component
public class MqttV3SampleState {

    private final List<ReceivedMessage> received = new CopyOnWriteArrayList<>();

    private final List<FailureMessage> failures = new CopyOnWriteArrayList<>();

    private final AtomicInteger intercepted = new AtomicInteger();

    public void record(MqttV3SampleMessage message, MqttV3InboundEnvelope envelope) {
        received.add(new ReceivedMessage(message.deviceId(), message.body(), envelope.topic(), envelope.qos(),
                envelope.receivedAt()));
    }

    public void recordIntercepted() {
        intercepted.incrementAndGet();
    }

    @EventListener
    public void onInboundFailure(MqttV3InboundFailureEvent event) {
        failures.add(new FailureMessage(event.getEnvelope().topic(), event.getFailure().getErrorCode(),
                event.getFailure().getMessage()));
    }

    public List<ReceivedMessage> received() {
        return List.copyOf(received);
    }

    public List<FailureMessage> failures() {
        return List.copyOf(failures);
    }

    public int intercepted() {
        return intercepted.get();
    }

    public record ReceivedMessage(String deviceId, String body, String topic, int qos, Instant receivedAt) {
    }

    public record FailureMessage(String topic, String code, String message) {
    }

}
