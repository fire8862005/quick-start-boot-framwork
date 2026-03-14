package org.dw.mqtt.transport;

import java.util.Collection;

import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.PublishResult;
import org.dw.mqtt.api.model.SubscriptionSpec;

/**
 * MQTT 内部传输适配器。
 * <p>
 * 该 SPI 仅供底层传输模块实现，业务侧统一通过 {@code MqttTransportClient} 使用传输能力。
 */
public interface MqttTransportAdapter {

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
     * 取消订阅。
     */
    void unsubscribe(String topic);

    /**
     * 当前连接是否可用。
     */
    boolean isConnected();
}
