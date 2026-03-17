package org.dw.mqtt.dispatch;

import java.util.List;

import org.dw.mqtt.api.gateway.MqttTransportClient;
import org.dw.mqtt.api.model.SubscriptionSpec;
import org.dw.mqtt.config.MqttModuleProperties;
import org.springframework.context.SmartLifecycle;

/**
 * MQTT 传输生命周期管理器。
 * <p>
 * 它把底层传输能力适配成 Spring 的 {@link SmartLifecycle}，
 * 这样应用可以选择自动启动，或者通过业务接口手动调用 `start/stop` 控制连接与订阅时机。
 */
public class MqttTransportLifecycle implements SmartLifecycle {

    private final MqttTransportClient mqttTransportClient;
    private final MqttModuleProperties properties;
    private volatile boolean running;

    public MqttTransportLifecycle(MqttTransportClient mqttTransportClient, MqttModuleProperties properties) {
        this.mqttTransportClient = mqttTransportClient;
        this.properties = properties;
    }

    @Override
    public synchronized void start() {
        // SmartLifecycle 可能被容器并发触发，串行化启动可避免重复 connect/subscribe。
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
    public synchronized void stop() {
        // 停止过程与启动共用同一把锁，避免重复 disconnect 或与启动交叉执行。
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
        // 当前约定以 inbound.auto-startup 作为整套 MQTT 生命周期的开关，
        // 因为“是否自动开始消费”通常比“是否自动允许发送”更能代表业务期望。
        return properties.getInbound().isAutoStartup();
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }
}
