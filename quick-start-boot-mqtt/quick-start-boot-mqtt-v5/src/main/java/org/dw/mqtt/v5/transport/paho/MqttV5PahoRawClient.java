package org.dw.mqtt.v5.transport.paho;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.common.support.MqttExceptionTranslator;
import org.dw.mqtt.common.support.MqttOperation;
import org.dw.mqtt.v5.api.MqttV5RawClient;
import org.dw.mqtt.v5.config.MqttV5Properties;
import org.dw.mqtt.v5.dispatch.MqttV5InboundDispatchService;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5OutboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5PublishResult;
import org.dw.mqtt.v5.model.MqttV5Subscription;
import org.dw.mqtt.v5.model.MqttV5UserProperty;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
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

    private volatile boolean inboundConnected;

    private volatile boolean outboundConnected;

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
        configureOutboundCallback();
    }

    @Override
    public synchronized void connect() {
        connectInboundIfNecessary();
        connectOutboundIfNecessary();
    }

    @Override
    public synchronized void disconnect() {
        disconnectQuietly(inboundClient, true);
        disconnectQuietly(outboundClient, false);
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
            token.waitForCompletion();
            return new MqttV5PublishResult(envelope.topic(), envelope.qos(), envelope.retained(), token.getMessageId(),
                    envelope.properties());
        }
        catch (Exception exception) {
            throw exceptionTranslator.translate(exception, MqttOperation.PUBLISH,
                    Map.of("topic", envelope.topic(), "clientId", properties.getOutbound().getClientId()));
        }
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
            inboundClient.subscribe(topics, qosArray).waitForCompletion();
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
            inboundClient.unsubscribe(topic).waitForCompletion();
        }
        catch (Exception exception) {
            throw exceptionTranslator.translate(exception, MqttOperation.UNSUBSCRIBE,
                    Map.of("clientId", properties.getInbound().getClientId(), "topic", topic));
        }
    }

    @Override
    public boolean isConnected() {
        boolean inboundReady = !properties.getInbound().isEnabled()
                || (inboundClient != null && inboundConnected && inboundClient.isConnected());
        boolean outboundReady = !properties.getOutbound().isEnabled()
                || (outboundClient != null && outboundConnected && outboundClient.isConnected());
        return inboundReady && outboundReady;
    }

    private void connectInboundIfNecessary() {
        synchronized (inboundLifecycleMonitor) {
            if (!properties.getInbound().isEnabled() || inboundClient == null || inboundClient.isConnected()) {
                return;
            }
            try {
                inboundClient.connect(inboundOptions).waitForCompletion();
                inboundConnected = true;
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
                outboundClient.connect(outboundOptions).waitForCompletion();
                outboundConnected = true;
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
                if (inbound) {
                    inboundConnected = false;
                }
                else {
                    outboundConnected = false;
                }
                return;
            }
            try {
                client.disconnect().waitForCompletion();
            }
            catch (Exception exception) {
                throw exceptionTranslator.translate(exception, MqttOperation.DISCONNECT,
                        Map.of("clientId", client.getClientId(), "direction", inbound ? "inbound" : "outbound"));
            }
            finally {
                if (inbound) {
                    inboundConnected = false;
                }
                else {
                    outboundConnected = false;
                }
            }
        }
    }

    private void configureInboundCallback() {
        if (inboundClient == null) {
            return;
        }
        inboundClient.setCallback(new MqttCallback() {
            @Override
            public void disconnected(org.eclipse.paho.mqttv5.client.MqttDisconnectResponse disconnectResponse) {
                inboundConnected = false;
                log.warn("MQTT v5 入站连接断开: clientId={}", properties.getInbound().getClientId());
            }

            @Override
            public void mqttErrorOccurred(org.eclipse.paho.mqttv5.common.MqttException exception) {
                inboundConnected = false;
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) {
                inboundDispatchService.dispatch(new MqttV5InboundEnvelope(properties.getInbound().getClientId(), topic,
                        message.getPayload(), message.getQos(), message.isRetained(), message.getId(), Instant.now(),
                        fromPahoProperties(message.getProperties())));
            }

            @Override
            public void deliveryComplete(org.eclipse.paho.mqttv5.client.IMqttToken token) {
            }

            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                inboundConnected = true;
            }

            @Override
            public void authPacketArrived(int reasonCode, MqttProperties properties) {
            }
        });
    }

    private void configureOutboundCallback() {
        if (outboundClient == null) {
            return;
        }
        outboundClient.setCallback(new MqttCallback() {
            @Override
            public void disconnected(org.eclipse.paho.mqttv5.client.MqttDisconnectResponse disconnectResponse) {
                outboundConnected = false;
            }

            @Override
            public void mqttErrorOccurred(org.eclipse.paho.mqttv5.common.MqttException exception) {
                outboundConnected = false;
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) {
            }

            @Override
            public void deliveryComplete(org.eclipse.paho.mqttv5.client.IMqttToken token) {
            }

            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                outboundConnected = true;
            }

            @Override
            public void authPacketArrived(int reasonCode, MqttProperties properties) {
            }
        });
    }

    private static MqttAsyncClient createInboundClient(MqttV5Properties properties) throws Exception {
        return properties.getInbound().isEnabled()
                ? new MqttAsyncClient(properties.getConnection().getUris()[0], properties.getInbound().getClientId())
                : null;
    }

    private static MqttAsyncClient createOutboundClient(MqttV5Properties properties) throws Exception {
        return properties.getOutbound().isEnabled()
                ? new MqttAsyncClient(properties.getConnection().getUris()[0], properties.getOutbound().getClientId())
                : null;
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
            Properties sslProperties = new Properties();
            if (properties.getConnection().getSslCertPath() != null
                    && !properties.getConnection().getSslCertPath().isBlank()) {
                sslProperties.setProperty("com.ibm.ssl.trustStore", properties.getConnection().getSslCertPath());
            }
            if (properties.getConnection().getSslCertPassword() != null
                    && !properties.getConnection().getSslCertPassword().isBlank()) {
                sslProperties.setProperty("com.ibm.ssl.trustStorePassword",
                        properties.getConnection().getSslCertPassword());
            }
            options.setSSLProperties(sslProperties);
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
            if (metadata.payloadFormatIndicator() != 0 && metadata.payloadFormatIndicator() != 1) {
                throw new MqttConfigurationException("MQTT v5 payloadFormatIndicator 仅支持 0 或 1");
            }
            mapped.setPayloadFormat(metadata.payloadFormatIndicator() == 1);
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
