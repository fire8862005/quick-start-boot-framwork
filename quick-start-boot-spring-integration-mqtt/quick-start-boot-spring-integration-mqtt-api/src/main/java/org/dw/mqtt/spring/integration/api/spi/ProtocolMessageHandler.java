package org.dw.mqtt.spring.integration.api.spi;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;

/**
 * 业务协议消息处理器。
 *
 * @param <T> 业务消息类型
 */
public interface ProtocolMessageHandler<T> {

    /**
     * 当前处理器支持的业务消息类型。
     */
    Class<T> payloadType();

    /**
     * 处理解码后的业务消息。
     */
    void handle(T payload, MqttInboundEnvelope envelope) throws Exception;
}
