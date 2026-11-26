package org.dw.mqtt.v3.api;

import java.util.List;
import org.dw.mqtt.v3.model.MqttV3OutboundEnvelope;
import org.dw.mqtt.v3.model.MqttV3PublishResult;
import org.dw.mqtt.v3.model.MqttV3Subscription;

/**
 * MQTT v3 原始客户端，高级场景可直接控制 topic、qos 和 retained。
 */
public interface MqttV3RawClient {

    void connect();

    void disconnect();

    MqttV3PublishResult publish(MqttV3OutboundEnvelope envelope);

    MqttV3PublishResult publish(byte[] payload);

    MqttV3PublishResult publish(String topic, byte[] payload);

    void subscribe(List<MqttV3Subscription> subscriptions);

    void unsubscribe(String topic);

    boolean isConnected();

    default void subscribe(MqttV3Subscription subscription) {
        subscribe(List.of(subscription));
    }

}
