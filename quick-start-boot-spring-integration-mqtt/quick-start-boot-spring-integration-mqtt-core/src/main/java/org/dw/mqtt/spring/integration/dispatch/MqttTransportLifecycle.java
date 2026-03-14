package org.dw.mqtt.spring.integration.dispatch;

import java.util.List;

import org.dw.mqtt.spring.integration.api.gateway.MqttTransportClient;
import org.dw.mqtt.spring.integration.api.model.SubscriptionSpec;
import org.dw.mqtt.spring.integration.config.SpringIntegrationMqttProperties;
import org.springframework.context.SmartLifecycle;

/**
 * MQTT 传输生命周期管理器。
 */
public class MqttTransportLifecycle implements SmartLifecycle {

    private final MqttTransportClient mqttTransportClient;
    private final SpringIntegrationMqttProperties properties;
    private volatile boolean running;

    public MqttTransportLifecycle(MqttTransportClient mqttTransportClient, SpringIntegrationMqttProperties properties) {
        this.mqttTransportClient = mqttTransportClient;
        this.properties = properties;
    }

    @Override
    public void start() {
        if (running) {
            return;
        }
        mqttTransportClient.connect();
        if (properties.getInbound().isEnabled()) {
            List<SubscriptionSpec> subscriptions = properties.getInbound().getSubscriptions().stream()
                    .map(each -> new SubscriptionSpec(each.getTopic(), each.getQos()))
                    .toList();
            mqttTransportClient.subscribe(subscriptions);
        }
        running = true;
    }

    @Override
    public void stop() {
        if (!running) {
            return;
        }
        mqttTransportClient.disconnect();
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public boolean isAutoStartup() {
        return properties.getInbound().isAutoStartup();
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }
}
