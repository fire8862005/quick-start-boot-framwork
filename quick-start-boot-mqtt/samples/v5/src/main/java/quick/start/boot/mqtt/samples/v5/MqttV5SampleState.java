package quick.start.boot.mqtt.samples.v5;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.dw.mqtt.v5.dispatch.MqttV5InboundFailureEvent;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5UserProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 保存示例运行结果，并把 MQTT 5 入站属性暴露给观察接口。
 */
@Component
public class MqttV5SampleState {
    private final List<ReceivedMessage> received = new CopyOnWriteArrayList<>();
    private final List<FailureMessage> failures = new CopyOnWriteArrayList<>();
    private final AtomicInteger intercepted = new AtomicInteger();

    public void record(MqttV5SampleMessage message, MqttV5InboundEnvelope envelope) {
        received.add(new ReceivedMessage(message.deviceId(), message.body(), envelope.topic(), envelope.qos(),
                envelope.receivedAt(), envelope.properties().userProperties(), envelope.properties().responseTopic()));
    }

    public void recordIntercepted() {
        intercepted.incrementAndGet();
    }

    @EventListener
    public void onInboundFailure(MqttV5InboundFailureEvent event) {
        failures.add(new FailureMessage(event.getEnvelope().topic(), event.getFailure().getErrorCode(), event.getFailure().getMessage()));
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

    public record ReceivedMessage(String deviceId, String body, String topic, int qos, Instant receivedAt,
                                  List<MqttV5UserProperty> userProperties, String responseTopic) {
    }

    public record FailureMessage(String topic, String code, String message) {
    }
}
