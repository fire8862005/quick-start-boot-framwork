package org.dw.mqtt.spring.integration.api.gateway;

import java.util.Collection;

import org.dw.mqtt.spring.integration.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.spring.integration.api.model.PublishResult;
import org.dw.mqtt.spring.integration.api.model.SubscriptionSpec;

/**
 * 面向高级场景的原始 MQTT 传输客户端。
 */
public interface MqttTransportClient {

    /**
     * 建立连接。
     */
    void connect();

    /**
     * 关闭连接。
     */
    void disconnect();

    /**
     * 发布原始 MQTT 报文。
     */
    PublishResult publish(MqttOutboundEnvelope envelope);

    /**
     * 批量订阅主题。
     */
    void subscribe(Collection<SubscriptionSpec> subscriptions);

    /**
     * 订阅单个主题。
     */
    default void subscribe(SubscriptionSpec subscription) {
        subscribe(java.util.List.of(subscription));
    }

    /**
     * 取消订阅。
     */
    void unsubscribe(String topic);

    /**
     * 当前连接是否可用。
     */
    boolean isConnected();
}
