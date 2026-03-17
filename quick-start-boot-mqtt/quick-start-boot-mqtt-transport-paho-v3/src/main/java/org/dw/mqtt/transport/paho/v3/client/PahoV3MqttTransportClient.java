package org.dw.mqtt.transport.paho.v3.client;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Properties;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.PublishResult;
import org.dw.mqtt.api.model.SubscriptionSpec;
import org.dw.mqtt.config.MqttModuleProperties;
import org.dw.mqtt.dispatch.InboundDispatchService;
import org.dw.mqtt.exception.MqttConfigurationException;
import org.dw.mqtt.support.MqttExceptionTranslator;
import org.dw.mqtt.support.MqttOperation;
import org.dw.mqtt.transport.MqttTransportAdapter;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 基于 Paho MQTT v3 的传输适配器。
 */
public class PahoV3MqttTransportClient implements MqttTransportAdapter {

    private static final Logger log = LoggerFactory.getLogger(PahoV3MqttTransportClient.class);

    private final MqttModuleProperties properties;
    private final InboundDispatchService inboundDispatchService;
    private final MqttExceptionTranslator exceptionTranslator;
    private final MqttAsyncClient inboundClient;
    private final MqttAsyncClient outboundClient;
    private final MqttConnectOptions inboundOptions;
    private final MqttConnectOptions outboundOptions;
    private final Object inboundLifecycleMonitor = new Object();
    private final Object outboundLifecycleMonitor = new Object();

    private volatile boolean inboundConnected;
    private volatile boolean outboundConnected;

    public PahoV3MqttTransportClient(MqttModuleProperties properties,
                                     InboundDispatchService inboundDispatchService,
                                     MqttExceptionTranslator exceptionTranslator) throws Exception {
        this(properties,
                inboundDispatchService,
                exceptionTranslator,
                createInboundClient(properties),
                createOutboundClient(properties),
                buildOptions(properties),
                buildOptions(properties));
    }

    PahoV3MqttTransportClient(MqttModuleProperties properties,
                              InboundDispatchService inboundDispatchService,
                              MqttExceptionTranslator exceptionTranslator,
                              MqttAsyncClient inboundClient,
                              MqttAsyncClient outboundClient,
                              MqttConnectOptions inboundOptions,
                              MqttConnectOptions outboundOptions) {
        this.properties = properties;
        this.inboundDispatchService = inboundDispatchService;
        this.exceptionTranslator = exceptionTranslator;
        this.inboundOptions = inboundOptions == null ? new MqttConnectOptions() : inboundOptions;
        this.outboundOptions = outboundOptions == null ? new MqttConnectOptions() : outboundOptions;
        this.inboundClient = inboundClient;
        this.outboundClient = outboundClient;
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
    public PublishResult publish(MqttOutboundEnvelope envelope) {
        if (!properties.getOutbound().isEnabled()) {
            throw new MqttConfigurationException("当前未启用 MQTT 出站能力");
        }
        connectOutboundIfNecessary();
        try {
            MqttMessage message = new MqttMessage(envelope.payload());
            message.setQos(envelope.qos());
            message.setRetained(envelope.retained());
            var token = outboundClient.publish(envelope.topic(), message);
            token.waitForCompletion();
            return new PublishResult(envelope.topic(), envelope.qos(), envelope.retained(), token.getMessageId(), envelope.properties());
        } catch (Exception exception) {
            throw exceptionTranslator.translate(exception,
                    MqttOperation.PUBLISH,
                    Map.of("topic", envelope.topic(), "clientId", properties.getOutbound().getClientId()));
        }
    }

    @Override
    public void subscribe(Collection<SubscriptionSpec> subscriptions) {
        if (!properties.getInbound().isEnabled()) {
            throw new MqttConfigurationException("当前未启用 MQTT 入站能力");
        }
        connectInboundIfNecessary();
        try {
            String[] topics = subscriptions.stream().map(SubscriptionSpec::topic).toArray(String[]::new);
            int[] qosArray = subscriptions.stream().mapToInt(SubscriptionSpec::qos).toArray();
            inboundClient.subscribe(topics, qosArray).waitForCompletion();
        } catch (Exception exception) {
            throw exceptionTranslator.translate(exception,
                    MqttOperation.SUBSCRIBE,
                    Map.of("clientId", properties.getInbound().getClientId()));
        }
    }

    @Override
    public void unsubscribe(String topic) {
        if (!properties.getInbound().isEnabled()) {
            throw new MqttConfigurationException("当前未启用 MQTT 入站能力");
        }
        connectInboundIfNecessary();
        try {
            inboundClient.unsubscribe(topic).waitForCompletion();
        } catch (Exception exception) {
            throw exceptionTranslator.translate(exception,
                    MqttOperation.UNSUBSCRIBE,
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
                log.info("MQTT v3 入站客户端已连接: clientId={}", properties.getInbound().getClientId());
            } catch (Exception exception) {
                throw exceptionTranslator.translate(exception,
                        MqttOperation.CONNECT,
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
                log.info("MQTT v3 出站客户端已连接: clientId={}", properties.getOutbound().getClientId());
            } catch (Exception exception) {
                throw exceptionTranslator.translate(exception,
                        MqttOperation.CONNECT,
                        Map.of("clientId", properties.getOutbound().getClientId(), "direction", "outbound"));
            }
        }
    }

    private void disconnectQuietly(MqttAsyncClient client, boolean inbound) {
        Object lifecycleMonitor = inbound ? inboundLifecycleMonitor : outboundLifecycleMonitor;
        synchronized (lifecycleMonitor) {
            if (client == null || !client.isConnected()) {
                if (inbound) {
                    inboundConnected = false;
                } else {
                    outboundConnected = false;
                }
                return;
            }
            try {
                client.disconnect().waitForCompletion();
            } catch (Exception exception) {
                throw exceptionTranslator.translate(exception,
                        MqttOperation.DISCONNECT,
                        Map.of("clientId", client.getClientId(), "direction", inbound ? "inbound" : "outbound"));
            } finally {
                if (inbound) {
                    inboundConnected = false;
                } else {
                    outboundConnected = false;
                }
            }
        }
    }

    private void configureInboundCallback() {
        if (inboundClient == null) {
            return;
        }
        inboundClient.setCallback(new MqttCallbackExtended() {
            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                inboundConnected = true;
                log.info("MQTT v3 入站连接完成: reconnect={}, serverURI={}", reconnect, serverURI);
            }

            @Override
            public void connectionLost(Throwable cause) {
                inboundConnected = false;
                log.warn("MQTT v3 入站连接丢失: clientId={}", properties.getInbound().getClientId(), cause);
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) {
                MqttInboundEnvelope envelope = new MqttInboundEnvelope(
                        properties.getInbound().getClientId(),
                        topic,
                        message.getPayload(),
                        message.getQos(),
                        message.isRetained(),
                        message.getId(),
                        Instant.now(),
                        Map.of());
                inboundDispatchService.dispatch(envelope);
            }

            @Override
            public void deliveryComplete(IMqttDeliveryToken token) {
                // 入站客户端无需处理投递完成事件。
            }
        });
    }

    private void configureOutboundCallback() {
        if (outboundClient == null) {
            return;
        }
        outboundClient.setCallback(new MqttCallbackExtended() {
            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                outboundConnected = true;
                log.info("MQTT v3 出站连接完成: reconnect={}, serverURI={}", reconnect, serverURI);
            }

            @Override
            public void connectionLost(Throwable cause) {
                outboundConnected = false;
                log.warn("MQTT v3 出站连接丢失: clientId={}", properties.getOutbound().getClientId(), cause);
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) {
                // 出站客户端不处理入站消息。
            }

            @Override
            public void deliveryComplete(IMqttDeliveryToken token) {
                log.debug("MQTT v3 消息发送完成: clientId={}, messageId={}", properties.getOutbound().getClientId(), token.getMessageId());
            }
        });
    }

    private static MqttAsyncClient createInboundClient(MqttModuleProperties properties) throws Exception {
        if (!properties.getInbound().isEnabled()) {
            return null;
        }
        return new MqttAsyncClient(properties.getConnection().getUris()[0],
                properties.getInbound().getClientId(),
                new MemoryPersistence());
    }

    private static MqttAsyncClient createOutboundClient(MqttModuleProperties properties) throws Exception {
        if (!properties.getOutbound().isEnabled()) {
            return null;
        }
        return new MqttAsyncClient(properties.getConnection().getUris()[0],
                properties.getOutbound().getClientId(),
                new MemoryPersistence());
    }

    private static MqttConnectOptions buildOptions(MqttModuleProperties properties) {
        MqttConnectOptions options = new MqttConnectOptions();
        options.setServerURIs(properties.getConnection().getUris());
        options.setCleanSession(properties.getConnection().isCleanSession());
        options.setAutomaticReconnect(properties.getConnection().isAutomaticReconnect());
        options.setConnectionTimeout(properties.getConnection().getConnectionTimeout());
        options.setKeepAliveInterval(properties.getConnection().getKeepAliveInterval());
        options.setMaxReconnectDelay(properties.getConnection().getMaxReconnectDelay());
        if (properties.getConnection().getUsername() != null && !properties.getConnection().getUsername().isBlank()) {
            options.setUserName(properties.getConnection().getUsername());
        }
        if (properties.getConnection().getPassword() != null) {
            options.setPassword(properties.getConnection().getPassword().toCharArray());
        }
        if (properties.getConnection().isSsl()) {
            options.setSSLProperties(buildSslProperties(properties));
        }
        return options;
    }

    private static Properties buildSslProperties(MqttModuleProperties properties) {
        Properties sslProperties = new Properties();
        if (properties.getConnection().getSslCertPath() != null && !properties.getConnection().getSslCertPath().isBlank()) {
            sslProperties.setProperty("com.ibm.ssl.trustStore", properties.getConnection().getSslCertPath());
        }
        if (properties.getConnection().getSslCertPassword() != null && !properties.getConnection().getSslCertPassword().isBlank()) {
            sslProperties.setProperty("com.ibm.ssl.trustStorePassword", properties.getConnection().getSslCertPassword());
        }
        return sslProperties;
    }
}
