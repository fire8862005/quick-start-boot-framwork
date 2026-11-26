package org.dw.mqtt.v5.transport.paho;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.common.exception.MqttPublishOutcomeUnknownException;
import org.dw.mqtt.common.support.MqttClientIdResolver;
import org.dw.mqtt.common.support.MqttExceptionTranslator;
import org.dw.mqtt.common.support.MqttOperation;
import org.dw.mqtt.common.support.MqttSslProperties;
import org.dw.mqtt.v5.api.MqttV5RawClient;
import org.dw.mqtt.v5.config.MqttV5Properties;
import org.dw.mqtt.v5.dispatch.MqttV5InboundDispatchService;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5OutboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5PublishResult;
import org.dw.mqtt.v5.model.MqttV5Subscription;
import org.dw.mqtt.v5.model.MqttV5UserProperty;
import org.eclipse.paho.mqttv5.client.MqttActionListener;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttClientException;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;
import org.eclipse.paho.mqttv5.common.packet.UserProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 基于 Paho v5 的 MQTT v5 原始客户端。
 */
public class MqttV5PahoRawClient implements MqttV5RawClient {

    private static final Logger log = LoggerFactory.getLogger(MqttV5PahoRawClient.class);

    private final MqttV5Properties properties;

    private final MqttV5InboundDispatchService inboundDispatchService;

    private final MqttExceptionTranslator exceptionTranslator;

    private final MqttAsyncClient inboundClient;

    private final MqttAsyncClient outboundClient;

    private final MqttConnectionOptions inboundOptions;

    private final MqttConnectionOptions outboundOptions;

    private final Object inboundLifecycleMonitor = new Object();

    private final Object outboundLifecycleMonitor = new Object();

    private final Map<String, Integer> subscriptionsByTopic = new ConcurrentHashMap<>();

    public MqttV5PahoRawClient(MqttV5Properties properties, MqttV5InboundDispatchService inboundDispatchService,
            MqttExceptionTranslator exceptionTranslator) throws Exception {
        this(properties, inboundDispatchService, exceptionTranslator, createInboundClient(properties),
                createOutboundClient(properties), buildOptions(properties), buildOptions(properties));
    }

    MqttV5PahoRawClient(MqttV5Properties properties, MqttV5InboundDispatchService inboundDispatchService,
            MqttExceptionTranslator exceptionTranslator, MqttAsyncClient inboundClient, MqttAsyncClient outboundClient,
            MqttConnectionOptions inboundOptions, MqttConnectionOptions outboundOptions) {
        this.properties = properties;
        this.inboundDispatchService = inboundDispatchService;
        this.exceptionTranslator = exceptionTranslator;
        this.inboundClient = inboundClient;
        this.outboundClient = outboundClient;
        this.inboundOptions = inboundOptions;
        this.outboundOptions = outboundOptions;
        configureInboundCallback();
    }

    @Override
    public synchronized void connect() {
        connectInboundIfNecessary();
        connectOutboundIfNecessary();
    }

    @Override
    public synchronized void disconnect() {
        try {
            disconnectQuietly(inboundClient, true);
        }
        finally {
            disconnectQuietly(outboundClient, false);
        }
    }

    @Override
    public MqttV5PublishResult publish(MqttV5OutboundEnvelope envelope) {
        if (!properties.getOutbound().isEnabled()) {
            throw new MqttConfigurationException("当前未启用 MQTT v5 出站能力");
        }
        connectOutboundIfNecessary();
        try {
            MqttMessage message = new MqttMessage(envelope.payload());
            message.setQos(envelope.qos());
            message.setRetained(envelope.retained());
            message.setProperties(toPahoProperties(envelope.properties()));
            var token = outboundClient.publish(envelope.topic(), message);
            awaitPublishCompletion(token, envelope.topic(), envelope.qos());
            return new MqttV5PublishResult(envelope.topic(), envelope.qos(), envelope.retained(), token.getMessageId(),
                    envelope.properties());
        }
        catch (Exception exception) {
            throw exceptionTranslator.translate(exception, MqttOperation.PUBLISH,
                    Map.of("topic", envelope.topic(), "clientId", properties.getOutbound().getClientId()));
        }
    }

    @Override
    public MqttV5PublishResult publish(byte[] payload) {
        String defaultTopic = properties.getOutbound().getDefaultTopic();
        if (defaultTopic == null || defaultTopic.isBlank()) {
            throw new MqttConfigurationException("未配置 spring.mqtt.v5.outbound.default-topic，无法使用默认主题发布");
        }
        return publish(defaultTopic, payload);
    }

    @Override
    public MqttV5PublishResult publish(String topic, byte[] payload) {
        return publish(new MqttV5OutboundEnvelope(topic, payload, properties.getOutbound().getDefaultQos(),
                properties.getOutbound().isRetained(), org.dw.mqtt.v5.model.MqttV5Properties.empty()));
    }

    @Override
    public void subscribe(List<MqttV5Subscription> subscriptions) {
        if (!properties.getInbound().isEnabled()) {
            throw new MqttConfigurationException("当前未启用 MQTT v5 入站能力");
        }
        if (subscriptions == null || subscriptions.isEmpty()) {
            return;
        }
        connectInboundIfNecessary();
        try {
            String[] topics = subscriptions.stream().map(MqttV5Subscription::topic).toArray(String[]::new);
            int[] qosArray = subscriptions.stream().mapToInt(MqttV5Subscription::qos).toArray();
            awaitCompletion(inboundClient.subscribe(topics, qosArray));
            subscriptions.forEach(each -> subscriptionsByTopic.put(each.topic(), each.qos()));
        }
        catch (Exception exception) {
            throw exceptionTranslator.translate(exception, MqttOperation.SUBSCRIBE,
                    Map.of("clientId", properties.getInbound().getClientId()));
        }
    }

    @Override
    public void unsubscribe(String topic) {
        if (!properties.getInbound().isEnabled()) {
            throw new MqttConfigurationException("当前未启用 MQTT v5 入站能力");
        }
        connectInboundIfNecessary();
        try {
            awaitCompletion(inboundClient.unsubscribe(topic));
            subscriptionsByTopic.remove(topic);
        }
        catch (Exception exception) {
            throw exceptionTranslator.translate(exception, MqttOperation.UNSUBSCRIBE,
                    Map.of("clientId", properties.getInbound().getClientId(), "topic", topic));
        }
    }

    @Override
    public boolean isConnected() {
        return isReady(properties.getInbound().isEnabled(), inboundClient)
                && isReady(properties.getOutbound().isEnabled(), outboundClient);
    }

    private boolean isReady(boolean enabled, MqttAsyncClient client) {
        return !enabled || (client != null && client.isConnected());
    }

    private void connectInboundIfNecessary() {
        synchronized (inboundLifecycleMonitor) {
            if (!properties.getInbound().isEnabled() || inboundClient == null || inboundClient.isConnected()) {
                return;
            }
            try {
                awaitCompletion(inboundClient.connect(inboundOptions));
                Map<String, Integer> subscriptions = Map.copyOf(subscriptionsByTopic);
                if (!subscriptions.isEmpty()) {
                    awaitCompletion(inboundClient.subscribe(subscriptions.keySet().toArray(String[]::new),
                            subscriptions.values().stream().mapToInt(Integer::intValue).toArray()));
                }
            }
            catch (Exception exception) {
                throw exceptionTranslator.translate(exception, MqttOperation.CONNECT,
                        Map.of("clientId", properties.getInbound().getClientId(), "direction", "inbound"));
            }
        }
    }

    private void connectOutboundIfNecessary() {
        synchronized (outboundLifecycleMonitor) {
            if (!properties.getOutbound().isEnabled() || outboundClient == null || outboundClient.isConnected()) {
                return;
            }
            try {
                awaitCompletion(outboundClient.connect(outboundOptions));
            }
            catch (Exception exception) {
                throw exceptionTranslator.translate(exception, MqttOperation.CONNECT,
                        Map.of("clientId", properties.getOutbound().getClientId(), "direction", "outbound"));
            }
        }
    }

    private void disconnectQuietly(MqttAsyncClient client, boolean inbound) {
        Object monitor = inbound ? inboundLifecycleMonitor : outboundLifecycleMonitor;
        synchronized (monitor) {
            if (client == null || !client.isConnected()) {
                return;
            }
            try {
                awaitCompletion(client.disconnect());
            }
            catch (Exception exception) {
                throw exceptionTranslator.translate(exception, MqttOperation.DISCONNECT,
                        Map.of("clientId", client.getClientId(), "direction", inbound ? "inbound" : "outbound"));
            }
        }
    }

    private void awaitPublishCompletion(IMqttToken token, String topic, int qos) throws Exception {
        try {
            awaitCompletion(token);
        }
        catch (org.eclipse.paho.mqttv5.common.MqttException exception) {
            if (exception.getReasonCode() == MqttClientException.REASON_CODE_CLIENT_TIMEOUT) {
                throw new MqttPublishOutcomeUnknownException("MQTT 发布等待超时，底层投递结果未知", exception,
                        Map.of("topic", topic, "clientId", properties.getOutbound().getClientId(), "qos", qos,
                                "actionTimeoutMillis", properties.getConnection().getActionTimeoutMillis(),
                                "deliveryOutcome", "UNKNOWN"));
            }
            throw exception;
        }
    }

    private void awaitCompletion(IMqttToken token) throws Exception {
        token.waitForCompletion(properties.getConnection().getActionTimeoutMillis());
    }

    private void restoreSubscriptions() {
        Map<String, Integer> subscriptions = Map.copyOf(subscriptionsByTopic);
        if (subscriptions.isEmpty()) {
            return;
        }
        try {
            // Paho 在回调线程处理 ACK，不能在此线程等待订阅完成。
            inboundClient.subscribe(subscriptions.keySet().toArray(String[]::new),
                    subscriptions.values().stream().mapToInt(Integer::intValue).toArray(), null,
                    new MqttActionListener() {
                        @Override
                        public void onSuccess(IMqttToken token) {
                        }

                        @Override
                        public void onFailure(IMqttToken token, Throwable exception) {
                            log.warn("MQTT 重连后恢复订阅失败: clientId={}", properties.getInbound().getClientId(), exception);
                        }
                    });
        }
        catch (Exception exception) {
            log.warn("MQTT 重连后恢复订阅失败: clientId={}", properties.getInbound().getClientId(), exception);
        }
    }

    private void configureInboundCallback() {
        if (inboundClient == null) {
            return;
        }
        inboundClient.setCallback(new MqttCallback() {
            @Override
            public void disconnected(org.eclipse.paho.mqttv5.client.MqttDisconnectResponse disconnectResponse) {
                log.warn("MQTT v5 入站连接断开: clientId={}", properties.getInbound().getClientId());
            }

            @Override
            public void mqttErrorOccurred(org.eclipse.paho.mqttv5.common.MqttException exception) {
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) {
                try {
                    inboundDispatchService.dispatch(new MqttV5InboundEnvelope(properties.getInbound().getClientId(),
                            topic, message.getPayload(), message.getQos(), message.isRetained(), message.getId(),
                            Instant.now(), fromPahoProperties(message.getProperties())));
                }
                catch (RuntimeException exception) {
                    // 避免单条入站消息异常逃逸到 Paho 回调线程并触发客户端断开。
                    log.warn("MQTT v5 入站回调处理异常: clientId={}, topic={}", properties.getInbound().getClientId(), topic,
                            exception);
                }
            }

            @Override
            public void deliveryComplete(org.eclipse.paho.mqttv5.client.IMqttToken token) {
            }

            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                if (reconnect) {
                    restoreSubscriptions();
                }
            }

            @Override
            public void authPacketArrived(int reasonCode, MqttProperties properties) {
            }
        });
    }

    private static MqttAsyncClient createInboundClient(MqttV5Properties properties) throws Exception {
        if (!properties.getInbound().isEnabled()) {
            return null;
        }
        boolean persistent = MqttClientIdResolver.isPersistentV5Session(properties.getConnection().isCleanStart(),
                properties.getConnection().getSessionExpiryIntervalSeconds());
        String clientId = MqttClientIdResolver.resolve(properties.getInbound().getClientId(), "v5", "in", persistent,
                "spring.mqtt.v5.inbound.client-id");
        properties.getInbound().setClientId(clientId);
        return new MqttAsyncClient(properties.getConnection().getUris()[0], clientId);
    }

    private static MqttAsyncClient createOutboundClient(MqttV5Properties properties) throws Exception {
        if (!properties.getOutbound().isEnabled()) {
            return null;
        }
        boolean persistent = MqttClientIdResolver.isPersistentV5Session(properties.getConnection().isCleanStart(),
                properties.getConnection().getSessionExpiryIntervalSeconds());
        String clientId = MqttClientIdResolver.resolve(properties.getOutbound().getClientId(), "v5", "out", persistent,
                "spring.mqtt.v5.outbound.client-id");
        properties.getOutbound().setClientId(clientId);
        return new MqttAsyncClient(properties.getConnection().getUris()[0], clientId);
    }

    private static MqttConnectionOptions buildOptions(MqttV5Properties properties) {
        MqttConnectionOptions options = new MqttConnectionOptions();
        options.setServerURIs(properties.getConnection().getUris());
        options.setCleanStart(properties.getConnection().isCleanStart());
        options.setAutomaticReconnect(properties.getConnection().isAutomaticReconnect());
        options.setConnectionTimeout(properties.getConnection().getConnectionTimeout());
        options.setKeepAliveInterval(properties.getConnection().getKeepAliveInterval());
        options.setMaxReconnectDelay(properties.getConnection().getMaxReconnectDelay());
        if (properties.getConnection().getSessionExpiryIntervalSeconds() != null) {
            options.setSessionExpiryInterval(properties.getConnection().getSessionExpiryIntervalSeconds());
        }
        if (properties.getConnection().getUsername() != null && !properties.getConnection().getUsername().isBlank()) {
            options.setUserName(properties.getConnection().getUsername());
        }
        if (properties.getConnection().getPassword() != null) {
            options.setPassword(properties.getConnection().getPassword().getBytes(StandardCharsets.UTF_8));
        }
        if (properties.getConnection().isSsl()) {
            options.setSSLProperties(MqttSslProperties.create(properties.getConnection().getSslCertPath(),
                    properties.getConnection().getSslCertPassword()));
        }
        return options;
    }

    private MqttProperties toPahoProperties(org.dw.mqtt.v5.model.MqttV5Properties metadata) {
        MqttProperties mapped = new MqttProperties();
        if (metadata == null) {
            return mapped;
        }
        if (metadata.responseTopic() != null) {
            mapped.setResponseTopic(metadata.responseTopic());
        }
        if (metadata.correlationData() != null) {
            mapped.setCorrelationData(metadata.correlationData());
        }
        if (metadata.contentType() != null) {
            mapped.setContentType(metadata.contentType());
        }
        if (metadata.payloadFormatIndicator() != null) {
            mapped.setPayloadFormat(payloadFormat(metadata.payloadFormatIndicator()));
        }
        if (metadata.messageExpiryIntervalSeconds() != null) {
            mapped.setMessageExpiryInterval(metadata.messageExpiryIntervalSeconds());
        }
        List<UserProperty> userProperties = new ArrayList<>();
        for (MqttV5UserProperty property : metadata.userProperties()) {
            userProperties.add(new UserProperty(property.key(), property.value()));
        }
        mapped.setUserProperties(userProperties);
        return mapped;
    }

    private boolean payloadFormat(int indicator) {
        if (indicator != 0 && indicator != 1) {
            throw new MqttConfigurationException("MQTT v5 payloadFormatIndicator 仅支持 0 或 1");
        }
        return indicator == 1;
    }

    private org.dw.mqtt.v5.model.MqttV5Properties fromPahoProperties(MqttProperties properties) {
        if (properties == null) {
            return org.dw.mqtt.v5.model.MqttV5Properties.empty();
        }
        List<MqttV5UserProperty> userProperties = new ArrayList<>();
        if (properties.getUserProperties() != null) {
            for (UserProperty property : properties.getUserProperties()) {
                userProperties.add(new MqttV5UserProperty(property.getKey(), property.getValue()));
            }
        }
        return new org.dw.mqtt.v5.model.MqttV5Properties(userProperties, properties.getResponseTopic(),
                properties.getCorrelationData(), properties.getContentType(), payloadFormatIndicator(properties),
                properties.getMessageExpiryInterval());
    }

    private Integer payloadFormatIndicator(MqttProperties properties) {
        try {
            return properties.getPayloadFormat() ? 1 : 0;
        }
        catch (NullPointerException ignored) {
            // Paho v5 部分版本用可空 Boolean 存储 payloadFormat，但 getter 返回 primitive
            // boolean；遇到空值时按未携带属性处理。
            return null;
        }
    }

}
