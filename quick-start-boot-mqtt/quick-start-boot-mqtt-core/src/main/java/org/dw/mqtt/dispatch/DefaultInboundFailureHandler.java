package org.dw.mqtt.dispatch;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.exception.MqttConfigurationException;
import org.dw.mqtt.exception.MqttConnectionException;
import org.dw.mqtt.exception.MqttException;
import org.dw.mqtt.exception.MqttExceptionCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 默认入站失败处理器。
 * <p>
 * 入站链路里所有未被业务显式处理的异常都会收敛到这里：
 * - 配置错误、连接错误继续向上抛，阻止应用在错误状态下继续运行
 * - 其他异常统一包装为 {@link MqttException} 并发布失败事件，方便业务侧订阅
 */
public class DefaultInboundFailureHandler implements InboundFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(DefaultInboundFailureHandler.class);

    private final ApplicationEventPublisher eventPublisher;

    public DefaultInboundFailureHandler(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @Override
    public void handle(MqttInboundEnvelope envelope, Throwable failure) {
        if (failure instanceof MqttConfigurationException || failure instanceof MqttConnectionException) {
            // 这两类问题说明系统处于不可恢复或需要人工干预的状态，
            // 不适合被吃掉后继续让容器“看起来还在正常运行”。
            throw failure instanceof RuntimeException runtimeException
                    ? runtimeException
                    : new IllegalStateException(failure);
        }
        MqttException mqttException = failure instanceof MqttException existing
                ? existing
                : new MqttException("MQTT_INBOUND_ERROR",
                MqttExceptionCategory.SYSTEM,
                false,
                "MQTT 入站分发失败",
                failure,
                buildContext(envelope, failure));
        log.warn("MQTT入站处理失败: protocolId={}, topic={}, clientId={}, messageId={}, errorCode={}, category={}, message={}",
                mqttException.getContext().getOrDefault("protocolId", ""),
                envelope == null ? "" : envelope.topic(),
                envelope == null ? "" : envelope.clientId(),
                envelope == null ? 0 : envelope.messageId(),
                mqttException.getErrorCode(),
                mqttException.getCategory(),
                mqttException.getMessage(),
                mqttException);
        if (eventPublisher != null) {
            // 失败事件是业务侧观测异常链路的统一出口，
            // sample、审计、监控都可以基于它挂监听器。
            eventPublisher.publishEvent(new MqttInboundFailureEvent(this, envelope, mqttException));
        }
    }

    private Map<String, Object> buildContext(MqttInboundEnvelope envelope, Throwable failure) {
        Map<String, Object> context = new LinkedHashMap<>();
        if (envelope != null) {
            context.put("topic", envelope.topic());
            context.put("clientId", envelope.clientId());
            context.put("messageId", envelope.messageId());
        }
        if (failure instanceof MqttException mqttException) {
            context.putAll(mqttException.getContext());
        }
        return context;
    }
}
