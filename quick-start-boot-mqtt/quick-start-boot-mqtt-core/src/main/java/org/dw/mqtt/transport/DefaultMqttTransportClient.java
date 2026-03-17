package org.dw.mqtt.transport;

import java.util.Collection;

import org.dw.mqtt.api.gateway.MqttTransportClient;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.PublishResult;
import org.dw.mqtt.api.model.SubscriptionSpec;

/**
 * 默认原始传输客户端。
 * <p>
 * 对外暴露统一的高级 MQTT 传输入口，内部委托给具体传输适配器实现。
 */
public class DefaultMqttTransportClient implements MqttTransportClient {

    private final MqttTransportAdapter transportAdapter;

    public DefaultMqttTransportClient(MqttTransportAdapter transportAdapter) {
        this.transportAdapter = transportAdapter;
    }

    @Override
    public void connect() {
        // 对外统一暴露 gateway 风格接口，实际动作全部委托给唯一 transport 适配器。
        transportAdapter.connect();
    }

    @Override
    public void disconnect() {
        transportAdapter.disconnect();
    }

    @Override
    public PublishResult publish(MqttOutboundEnvelope envelope) {
        return transportAdapter.publish(envelope);
    }

    @Override
    public void subscribe(Collection<SubscriptionSpec> subscriptions) {
        transportAdapter.subscribe(subscriptions);
    }

    @Override
    public void unsubscribe(String topic) {
        transportAdapter.unsubscribe(topic);
    }

    @Override
    public boolean isConnected() {
        return transportAdapter.isConnected();
    }
}
