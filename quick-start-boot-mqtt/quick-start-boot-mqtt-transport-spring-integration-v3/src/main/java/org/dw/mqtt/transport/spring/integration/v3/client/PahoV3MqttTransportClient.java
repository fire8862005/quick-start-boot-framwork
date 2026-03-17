package org.dw.mqtt.transport.spring.integration.v3.client;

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
import org.dw.mqtt.transport.spring.integration.v3.support.SpringIntegrationV3InboundMessageHandler;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.outbound.MqttPahoMessageHandler;

/**
 * 基于 Spring Integration MQTT v3 的传输适配器。
 * <p>
 * 与 Paho 直连版相比，这里真正控制的是 Spring Integration 的 inbound adapter 和 outbound handler
 * 生命周期，而不是直接操作底层 MQTT 客户端。
 */
public class PahoV3MqttTransportClient implements MqttTransportAdapter {

    private final MqttModuleProperties properties;
    private final MqttPahoMessageDrivenChannelAdapter inboundAdapter;
    private final MqttPahoMessageHandler outboundHandler;
    private final MqttExceptionTranslator exceptionTranslator;
    private final Map<String, Integer> subscribedTopics = new ConcurrentHashMap<>();
    private final Object inboundMonitor = new Object();
    private final Object outboundMonitor = new Object();

    public PahoV3MqttTransportClient(MqttModuleProperties properties,
                                     MqttPahoMessageDrivenChannelAdapter inboundAdapter,
                                     MqttPahoMessageHandler outboundHandler,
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
            // publish 前惰性启动 outbound handler，确保只在需要发送时拉起发送链路。
            startOutboundIfNecessary();
        }
        try {
            outboundHandler.handleMessage(SpringIntegrationV3InboundMessageHandler.toMessage(envelope));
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
                        // 已知本地状态和目标状态一致时，直接跳过，避免重复 addTopic。
                        continue;
                    }
                    if (configuredOnAdapter) {
                        // 启动时就在 adapter 上声明的主题，不需要再次 addTopic，但要补齐本地缓存。
                        subscribedTopics.put(subscription.topic(), subscription.qos());
                        continue;
                    }
                    if (existingQos != null) {
                        // Spring Integration 没有独立的“更新 QoS”API，因此采用 remove + add 显式替换。
                        inboundAdapter.removeTopic(subscription.topic());
                    }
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
                    // 本地根本不知道这个 topic，就不再调用 removeTopic，保证退订幂等。
                    return;
                }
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
                // inbound 生命周期、订阅变更和退订全部共用一把锁，避免运行状态与本地缓存脱节。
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
                // publish 并发场景下也只允许一个线程真正完成首次 outbound start。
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
