package org.dw.mqtt.v5.dispatch;

import java.util.List;
import org.springframework.context.SmartLifecycle;
import org.dw.mqtt.v5.api.MqttV5RawClient;
import org.dw.mqtt.v5.config.MqttV5Properties;
import org.dw.mqtt.v5.model.MqttV5Subscription;

/**
 * MQTT V5 入站生命周期管理器。
 */
public class MqttV5TransportLifecycle implements SmartLifecycle {

    private final MqttV5RawClient rawClient;

    private final MqttV5Properties properties;

    private volatile boolean running;

    public MqttV5TransportLifecycle(MqttV5RawClient rawClient, MqttV5Properties properties) {
        this.rawClient = rawClient;
        this.properties = properties;
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        if (properties.getInbound().isEnabled()) {
            List<MqttV5Subscription> subscriptions = properties.getInbound()
                .getSubscriptions()
                .stream()
                .map(each -> new MqttV5Subscription(each.getTopic(), each.getQos()))
                .toList();
            rawClient.subscribe(subscriptions);
        }
        running = true;
    }

    @Override
    public synchronized void stop() {
        if (!running) {
            return;
        }
        rawClient.disconnect();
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
