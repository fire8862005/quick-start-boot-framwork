package quick.start.boot.mqtt.samples.pv3;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.dispatch.MqttInboundFailureEvent;
import org.dw.mqtt.exception.MqttException;
import org.springframework.stereotype.Component;

/**
 * sample 运行时状态仓库。
 * <p>
 * 这个类只做两件事：
 * - 把最近收到的业务消息缓存下来，方便通过 HTTP 查看
 * - 把最近的失败事件缓存下来，方便理解统一失败链路
 */
@Component
public class Pv3SampleStateStore {

    private static final int MAX_SIZE = 20;

    private final CopyOnWriteArrayList<ReceivedMessage> receivedMessages = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<FailureRecord> failures = new CopyOnWriteArrayList<>();

    public void recordReceived(Pv3SampleDeviceUpMessage payload, MqttInboundEnvelope envelope) {
        receivedMessages.add(new ReceivedMessage(
                payload.deviceId(),
                payload.body(),
                envelope.topic(),
                envelope.messageId(),
                envelope.properties(),
                envelope.receivedAt()));
        trim(receivedMessages);
    }

    public void recordFailure(MqttInboundFailureEvent event) {
        Throwable failure = event.getFailure();
        String errorCode = failure instanceof MqttException mqttException ? mqttException.getErrorCode() : "";
        String category = failure instanceof MqttException mqttException ? String.valueOf(mqttException.getCategory()) : "";
        failures.add(new FailureRecord(
                event.getEnvelope() == null ? "" : event.getEnvelope().topic(),
                failure.getClass().getSimpleName(),
                errorCode,
                category,
                failure.getMessage(),
                Instant.now()));
        trim(failures);
    }

    public List<ReceivedMessage> receivedMessages() {
        return List.copyOf(receivedMessages);
    }

    public List<FailureRecord> failures() {
        return List.copyOf(failures);
    }

    public void clear() {
        receivedMessages.clear();
        failures.clear();
    }

    private <T> void trim(CopyOnWriteArrayList<T> list) {
        while (list.size() > MAX_SIZE) {
            list.remove(0);
        }
    }

    /**
     * 最近收到的业务消息快照。
     */
    public record ReceivedMessage(
            String deviceId,
            String body,
            String topic,
            int messageId,
            Map<String, Object> properties,
            Instant receivedAt) {
    }

    /**
     * 最近的失败事件快照。
     */
    public record FailureRecord(
            String topic,
            String failureType,
            String errorCode,
            String category,
            String message,
            Instant occurredAt) {
    }
}
