package org.dw.mqtt.spring.integration.api.gateway;

import org.dw.mqtt.spring.integration.api.model.ProtocolSendRequest;
import org.dw.mqtt.spring.integration.api.model.PublishResult;

/**
 * 面向业务的统一协议发送出口。
 */
public interface ProtocolGateway {

    /**
     * 发送业务协议消息。
     */
    <T> PublishResult send(ProtocolSendRequest<T> request);

    /**
     * 使用最小请求发送业务协议消息。
     */
    default <T> PublishResult send(String protocolId, T payload) {
        return send(ProtocolSendRequest.of(protocolId, payload));
    }
}
