package org.dw.mqtt.spring.integration.api.spi;

import java.util.List;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.spring.integration.api.model.ProtocolSendRequest;

/**
 * 业务协议适配器。
 *
 * @param <T> 业务消息类型
 */
public interface BusinessProtocolAdapter<T> {

    /**
     * 协议唯一标识。
     */
    String protocolId();

    /**
     * 当前协议对应的业务消息类型。
     */
    Class<T> payloadType();

    /**
     * 当前协议声明的入站主题模式。
     * <p>
     * 该列表主要用于启动期冲突检查，运行期是否真正匹配仍以 {@link #supports(MqttInboundEnvelope)} 为准。
     */
    default List<String> inboundTopicPatterns() {
        return List.of();
    }

    /**
     * 判断当前入站报文是否由本协议处理。
     */
    boolean supports(MqttInboundEnvelope envelope);

    /**
     * 将 MQTT 报文解码为业务消息。
     */
    T decode(MqttInboundEnvelope envelope);

    /**
     * 将业务消息编码为 MQTT 出站报文。
     */
    MqttOutboundEnvelope encode(ProtocolSendRequest<T> request);
}
