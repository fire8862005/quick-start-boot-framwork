package org.dw.mqtt.v3.dispatch;

import java.util.List;
import org.springframework.context.SmartLifecycle;
import org.dw.mqtt.v3.api.MqttV3RawClient;
import org.dw.mqtt.v3.config.MqttV3Properties;
import org.dw.mqtt.v3.model.MqttV3Subscription;

/**
 * MQTT V3 入站生命周期管理器。
 */
public class MqttV3TransportLifecycle implements SmartLifecycle {

    private final MqttV3RawClient rawClient;

    private final MqttV3Properties properties;

    private volatile boolean running;

    public MqttV3TransportLifecycle(MqttV3RawClient rawClient, MqttV3Properties properties) {
        this.rawClient = rawClient;
        this.properties = properties;
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        if (properties.getInbound().isEnabled()) {
            List<MqttV3Subscription> subscriptions = properties.getInbound()
                .getSubscriptions()
                .stream()
                .map(each -> new MqttV3Subscription(each.getTopic(), each.getQos()))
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
