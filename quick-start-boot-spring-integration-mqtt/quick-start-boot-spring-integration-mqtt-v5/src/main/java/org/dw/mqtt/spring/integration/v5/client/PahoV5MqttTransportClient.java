package org.dw.mqtt.spring.integration.v5.client;

import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.mqtt.spring.integration.api.gateway.MqttTransportClient;
import org.dw.mqtt.spring.integration.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.spring.integration.api.model.PublishResult;
import org.dw.mqtt.spring.integration.api.model.SubscriptionSpec;
import org.dw.mqtt.spring.integration.config.SpringIntegrationMqttProperties;
import org.dw.mqtt.spring.integration.exception.MqttConfigurationException;
import org.dw.mqtt.spring.integration.support.MqttExceptionTranslator;
import org.dw.mqtt.spring.integration.support.MqttOperation;
import org.dw.mqtt.spring.integration.v5.support.SpringIntegrationV5InboundMessageHandler;
import org.springframework.integration.mqtt.inbound.Mqttv5PahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.outbound.Mqttv5PahoMessageHandler;

/**
 * 基于 Spring Integration MQTT v5 的传输客户端。
 */
public class PahoV5MqttTransportClient implements MqttTransportClient {

    private final SpringIntegrationMqttProperties properties;
    private final Mqttv5PahoMessageDrivenChannelAdapter inboundAdapter;
    private final Mqttv5PahoMessageHandler outboundHandler;
    private final MqttExceptionTranslator exceptionTranslator;
    private final Map<String, Integer> subscribedTopics = new ConcurrentHashMap<>();

    public PahoV5MqttTransportClient(SpringIntegrationMqttProperties properties,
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
        startOutboundIfNecessary();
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
        startInboundIfNecessary();
        try {
            for (SubscriptionSpec subscription : subscriptions) {
                Integer existingQos = subscribedTopics.get(subscription.topic());
                boolean configuredOnAdapter = inboundAdapter != null
                        && Arrays.asList(inboundAdapter.getTopic()).contains(subscription.topic());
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
                inboundAdapter.addTopic(subscription.topic(), subscription.qos());
                subscribedTopics.put(subscription.topic(), subscription.qos());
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
        startInboundIfNecessary();
        try {
            inboundAdapter.removeTopic(topic);
            subscribedTopics.remove(topic);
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

    private void startOutboundIfNecessary() {
        if (!properties.getOutbound().isEnabled() || outboundHandler == null || outboundHandler.isRunning()) {
            return;
        }
        try {
            outboundHandler.start();
        } catch (RuntimeException runtimeException) {
            throw exceptionTranslator.translate(runtimeException,
                    MqttOperation.CONNECT,
                    Map.of("clientId", properties.getOutbound().getClientId(), "direction", "outbound"));
        }
    }

    private void stopInboundIfNecessary() {
        if (!properties.getInbound().isEnabled() || inboundAdapter == null || !inboundAdapter.isRunning()) {
            return;
        }
        try {
            inboundAdapter.stop();
        } catch (RuntimeException runtimeException) {
            throw exceptionTranslator.translate(runtimeException,
                    MqttOperation.DISCONNECT,
                    Map.of("clientId", properties.getInbound().getClientId(), "direction", "inbound"));
        }
    }

    private void stopOutboundIfNecessary() {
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
