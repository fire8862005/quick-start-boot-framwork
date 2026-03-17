package org.dw.mqtt.dispatch;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.springframework.context.ApplicationEvent;

/**
 * MQTT 入站失败事件。
 * <p>
 * 业务侧可以监听这个 Spring 事件，统一接收协议解码失败、业务处理失败、限流拒绝等入站异常。
 */
public class MqttInboundFailureEvent extends ApplicationEvent {

    private final MqttInboundEnvelope envelope;
    private final Throwable failure;

    public MqttInboundFailureEvent(Object source, MqttInboundEnvelope envelope, Throwable failure) {
        super(source);
        this.envelope = envelope;
        this.failure = failure;
    }

    /**
     * 失败时对应的入站报文；如果异常发生得太早，可能为 {@code null}。
     */
    public MqttInboundEnvelope getEnvelope() {
        return envelope;
    }

    /**
     * 最终对外暴露的失败对象，通常已经被统一包装成 {@link org.dw.mqtt.exception.MqttException}。
     */
    public Throwable getFailure() {
        return failure;
    }
}
