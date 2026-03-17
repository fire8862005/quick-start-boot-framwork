package org.dw.mqtt.transport.spring.integration.v5.client;

import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.PublishResult;
import org.dw.mqtt.api.model.SubscriptionSpec;
import org.dw.mqtt.config.MqttModuleProperties;
import org.dw.mqtt.exception.MqttConfigurationException;
import org.dw.mqtt.support.MqttExceptionTranslator;
import org.dw.mqtt.support.MqttOperation;
import org.dw.mqtt.transport.MqttTransportAdapter;
import org.dw.mqtt.transport.spring.integration.v5.support.SpringIntegrationV5InboundMessageHandler;
import org.springframework.integration.mqtt.inbound.Mqttv5PahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.outbound.Mqttv5PahoMessageHandler;

/**
 * 基于 Spring Integration MQTT v5 的传输适配器。
 * <p>
 * 负责控制 v5 inbound adapter / outbound handler 的生命周期，并在本地维护已知订阅缓存，
 * 让并发订阅、退订场景更稳定。
 */
public class PahoV5MqttTransportClient implements MqttTransportAdapter {

    private final MqttModuleProperties properties;
    private final Mqttv5PahoMessageDrivenChannelAdapter inboundAdapter;
    private final Mqttv5PahoMessageHandler outboundHandler;
    private final MqttExceptionTranslator exceptionTranslator;
    private final Map<String, Integer> subscribedTopics = new ConcurrentHashMap<>();
    private final Object inboundMonitor = new Object();
    private final Object outboundMonitor = new Object();

    public PahoV5MqttTransportClient(MqttModuleProperties properties,
                                     Mqttv5PahoMessageDrivenChannelAdapter inboundAdapter,
                                     Mqttv5PahoMessageHandler outboundHandler,
                                     MqttExceptionTranslator exceptionTranslator) {
        this.properties = properties;
        this.inboundAdapter = inboundAdapter;
        this.outboundHandler = outboundHandler;
        this.exceptionTranslator = exceptionTranslator;
    }

    @Override
    public synchronized void connect() {
        startInboundIfNecessary();
        startOutboundIfNecessary();
    }

    @Override
    public synchronized void disconnect() {
        stopInboundIfNecessary();
        stopOutboundIfNecessary();
    }

    @Override
    public PublishResult publish(MqttOutboundEnvelope envelope) {
        if (!properties.getOutbound().isEnabled() || outboundHandler == null) {
            throw new MqttConfigurationException("当前未启用 MQTT 出站能力");
        }
        synchronized (outboundMonitor) {
            // publish 前惰性启动 outbound handler，避免只消费不发送时提前拉起链路。
            startOutboundIfNecessary();
        }
        try {
            outboundHandler.handleMessage(SpringIntegrationV5InboundMessageHandler.toMessage(envelope));
            return new PublishResult(envelope.topic(), envelope.qos(), envelope.retained(), -1, envelope.properties());
        } catch (RuntimeException runtimeException) {
            throw exceptionTranslator.translate(runtimeException,
                    MqttOperation.PUBLISH,
                    Map.of("topic", envelope.topic(), "clientId", properties.getOutbound().getClientId()));
        }
    }

    @Override
    public void subscribe(Collection<SubscriptionSpec> subscriptions) {
        if (!properties.getInbound().isEnabled() || inboundAdapter == null) {
            throw new MqttConfigurationException("当前未启用 MQTT 入站能力");
        }
        if (subscriptions == null || subscriptions.isEmpty()) {
            return;
        }
        try {
            synchronized (inboundMonitor) {
                startInboundIfNecessary();
                for (SubscriptionSpec subscription : subscriptions) {
                    Integer existingQos = subscribedTopics.get(subscription.topic());
                    boolean configuredOnAdapter = Arrays.asList(inboundAdapter.getTopic()).contains(subscription.topic());
                    if (existingQos != null && existingQos == subscription.qos()) {
                        continue;
                    }
                    if (configuredOnAdapter) {
                        subscribedTopics.put(subscription.topic(), subscription.qos());
                        continue;
                    }
                    if (existingQos != null) {
                        inboundAdapter.removeTopic(subscription.topic());
                    }
                    // addTopic 的真实状态和本地缓存必须一起更新，避免并发下重复添加。
                    inboundAdapter.addTopic(subscription.topic(), subscription.qos());
                    subscribedTopics.put(subscription.topic(), subscription.qos());
                }
            }
        } catch (RuntimeException runtimeException) {
            throw exceptionTranslator.translate(runtimeException,
                    MqttOperation.SUBSCRIBE,
                    Map.of("clientId", properties.getInbound().getClientId()));
        }
    }

    @Override
    public void unsubscribe(String topic) {
        if (!properties.getInbound().isEnabled() || inboundAdapter == null) {
            throw new MqttConfigurationException("当前未启用 MQTT 入站能力");
        }
        try {
            synchronized (inboundMonitor) {
                startInboundIfNecessary();
                Integer removedQos = subscribedTopics.remove(topic);
                boolean configuredOnAdapter = Arrays.asList(inboundAdapter.getTopic()).contains(topic);
                if (removedQos == null && !configuredOnAdapter) {
                    return;
                }
                // 只有确认本地存在或 adapter 初始配置里存在该 topic 时，才真正调用 removeTopic。
                inboundAdapter.removeTopic(topic);
            }
        } catch (RuntimeException runtimeException) {
            throw exceptionTranslator.translate(runtimeException,
                    MqttOperation.UNSUBSCRIBE,
                    Map.of("clientId", properties.getInbound().getClientId(), "topic", topic));
        }
    }

    @Override
    public boolean isConnected() {
        boolean inboundReady = !properties.getInbound().isEnabled()
                || (inboundAdapter != null && inboundAdapter.isRunning());
        boolean outboundReady = !properties.getOutbound().isEnabled()
                || (outboundHandler != null && outboundHandler.isRunning());
        return inboundReady && outboundReady;
    }

    private void startInboundIfNecessary() {
        synchronized (inboundMonitor) {
            if (!properties.getInbound().isEnabled() || inboundAdapter == null || inboundAdapter.isRunning()) {
                return;
            }
            try {
                inboundAdapter.start();
            } catch (RuntimeException runtimeException) {
                throw exceptionTranslator.translate(runtimeException,
                        MqttOperation.CONNECT,
                        Map.of("clientId", properties.getInbound().getClientId(), "direction", "inbound"));
            }
        }
    }

    private void startOutboundIfNecessary() {
        synchronized (outboundMonitor) {
            if (!properties.getOutbound().isEnabled() || outboundHandler == null || outboundHandler.isRunning()) {
                return;
            }
            try {
                // outbound 启动与 publish 前检查共享同一把锁，避免首次启动被并发触发多次。
                outboundHandler.start();
            } catch (RuntimeException runtimeException) {
                throw exceptionTranslator.translate(runtimeException,
                        MqttOperation.CONNECT,
                        Map.of("clientId", properties.getOutbound().getClientId(), "direction", "outbound"));
            }
        }
    }

    private void stopInboundIfNecessary() {
        synchronized (inboundMonitor) {
            if (!properties.getInbound().isEnabled() || inboundAdapter == null || !inboundAdapter.isRunning()) {
                return;
            }
            try {
                // stop 与 subscribe / unsubscribe 共用同一把锁，避免生命周期和订阅缓存交叉修改。
                inboundAdapter.stop();
            } catch (RuntimeException runtimeException) {
                throw exceptionTranslator.translate(runtimeException,
                        MqttOperation.DISCONNECT,
                        Map.of("clientId", properties.getInbound().getClientId(), "direction", "inbound"));
            }
        }
    }

    private void stopOutboundIfNecessary() {
        synchronized (outboundMonitor) {
            if (!properties.getOutbound().isEnabled() || outboundHandler == null || !outboundHandler.isRunning()) {
                return;
            }
            try {
                outboundHandler.stop();
            } catch (RuntimeException runtimeException) {
                throw exceptionTranslator.translate(runtimeException,
                        MqttOperation.DISCONNECT,
                        Map.of("clientId", properties.getOutbound().getClientId(), "direction", "outbound"));
            }
        }
    }
}
