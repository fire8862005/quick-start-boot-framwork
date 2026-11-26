package org.dw.mqtt.v5.api;

import java.util.List;
import org.dw.mqtt.v5.model.MqttV5OutboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5PublishResult;
import org.dw.mqtt.v5.model.MqttV5Subscription;

/**
 * MQTT v5 原始客户端。
 */
public interface MqttV5RawClient {

    void connect();

    void disconnect();

    MqttV5PublishResult publish(MqttV5OutboundEnvelope envelope);

    MqttV5PublishResult publish(byte[] payload);

    MqttV5PublishResult publish(String topic, byte[] payload);

    void subscribe(List<MqttV5Subscription> subscriptions);

    void unsubscribe(String topic);

    boolean isConnected();

    default void subscribe(MqttV5Subscription subscription) {
        subscribe(List.of(subscription));
    }

}
