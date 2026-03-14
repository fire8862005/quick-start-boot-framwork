package org.dw.mqtt.dispatch;

import org.dw.mqtt.api.model.MqttInboundEnvelope;

/**
 * 入站失败统一处理器。
 */
public interface InboundFailureHandler {

    /**
     * 处理入站分发失败。
     */
    void handle(MqttInboundEnvelope envelope, Throwable failure);
}
