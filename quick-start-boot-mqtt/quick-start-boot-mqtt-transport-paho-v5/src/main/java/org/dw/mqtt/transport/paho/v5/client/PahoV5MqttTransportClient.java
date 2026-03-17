package org.dw.mqtt.transport.paho.v5.client;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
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
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;
import org.eclipse.paho.mqttv5.common.packet.UserProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 基于 Paho MQTT v5 的传输适配器。
 * <p>
 * 设计思路与 v3 版保持一致：入站/出站拆成两套客户端，统一暴露单个 transport SPI，
 * 同时补充 v5 properties 与框架 metadata 的双向映射。
 */
public class PahoV5MqttTransportClient implements MqttTransportAdapter {

    private static final Logger log = LoggerFactory.getLogger(PahoV5MqttTransportClient.class);

    private final MqttModuleProperties properties;
    private final InboundDispatchService inboundDispatchService;
    private final MqttExceptionTranslator exceptionTranslator;
    private final MqttAsyncClient inboundClient;
    private final MqttAsyncClient outboundClient;
    private final MqttConnectionOptions inboundOptions;
    private final MqttConnectionOptions outboundOptions;
    private final Object inboundLifecycleMonitor = new Object();
    private final Object outboundLifecycleMonitor = new Object();

    private volatile boolean inboundConnected;
    private volatile boolean outboundConnected;

    public PahoV5MqttTransportClient(MqttModuleProperties properties,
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

    PahoV5MqttTransportClient(MqttModuleProperties properties,
                              InboundDispatchService inboundDispatchService,
                              MqttExceptionTranslator exceptionTranslator,
                              MqttAsyncClient inboundClient,
                              MqttAsyncClient outboundClient,
                              MqttConnectionOptions inboundOptions,
                              MqttConnectionOptions outboundOptions) {
        this.properties = properties;
        this.inboundDispatchService = inboundDispatchService;
        this.exceptionTranslator = exceptionTranslator;
        this.inboundOptions = inboundOptions == null ? new MqttConnectionOptions() : inboundOptions;
        this.outboundOptions = outboundOptions == null ? new MqttConnectionOptions() : outboundOptions;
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
        // 出站连接按需建立，避免只消费不发送的应用持有一条无用连接。
        connectOutboundIfNecessary();
        try {
            MqttMessage message = new MqttMessage(envelope.payload());
            message.setQos(envelope.qos());
            message.setRetained(envelope.retained());
            // v5 扩展属性统一落到 user properties，框架层只保留最通用的键值语义。
            message.setProperties(toV5Properties(envelope.properties()));
            var token = outboundClient.publish(envelope.topic(), message);
            token.waitForCompletion();
            return new PublishResult(envelope.topic(),
                    envelope.qos(),
                    envelope.retained(),
                    token.getMessageId(),
                    envelope.properties());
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
                // 入站首次建连和并发 subscribe 共享同一方向锁，确保只会 connect 一次。
                inboundClient.connect(inboundOptions).waitForCompletion();
                inboundConnected = true;
                log.info("MQTT v5 入站客户端已连接: clientId={}", properties.getInbound().getClientId());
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
                // publish 并发场景下只允许一个线程完成首次出站建连。
                outboundClient.connect(outboundOptions).waitForCompletion();
                outboundConnected = true;
                log.info("MQTT v5 出站客户端已连接: clientId={}", properties.getOutbound().getClientId());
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
        inboundClient.setCallback(new MqttCallback() {
            @Override
            public void disconnected(org.eclipse.paho.mqttv5.client.MqttDisconnectResponse disconnectResponse) {
                inboundConnected = false;
                log.warn("MQTT v5 入站连接断开: clientId={}, returnCode={}, reason={}",
                        properties.getInbound().getClientId(),
                        disconnectResponse.getReturnCode(),
                        disconnectResponse.getReasonString());
            }

            @Override
            public void mqttErrorOccurred(org.eclipse.paho.mqttv5.common.MqttException exception) {
                inboundConnected = false;
                log.warn("MQTT v5 入站出现异常: clientId={}", properties.getInbound().getClientId(), exception);
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) {
                // 在 transport 边界把 v5 properties 拉平成普通 Map，
                // 让后续 dispatch 链路不必关心底层协议版本差异。
                MqttInboundEnvelope envelope = new MqttInboundEnvelope(
                        properties.getInbound().getClientId(),
                        topic,
                        message.getPayload(),
                        message.getQos(),
                        message.isRetained(),
                        message.getId(),
                        Instant.now(),
                        fromV5Properties(message.getProperties()));
                inboundDispatchService.dispatch(envelope);
            }

            @Override
            public void deliveryComplete(org.eclipse.paho.mqttv5.client.IMqttToken token) {
                // 入站客户端无需处理投递完成事件。
            }

            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                inboundConnected = true;
                log.info("MQTT v5 入站连接完成: reconnect={}, serverURI={}", reconnect, serverURI);
            }

            @Override
            public void authPacketArrived(int reasonCode, MqttProperties properties) {
                log.debug("MQTT v5 入站认证包到达: reasonCode={}", reasonCode);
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
                log.warn("MQTT v5 出站连接断开: clientId={}, returnCode={}, reason={}",
                        properties.getOutbound().getClientId(),
                        disconnectResponse.getReturnCode(),
                        disconnectResponse.getReasonString());
            }

            @Override
            public void mqttErrorOccurred(org.eclipse.paho.mqttv5.common.MqttException exception) {
                outboundConnected = false;
                log.warn("MQTT v5 出站出现异常: clientId={}", properties.getOutbound().getClientId(), exception);
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) {
                // 出站客户端不处理入站消息。
            }

            @Override
            public void deliveryComplete(org.eclipse.paho.mqttv5.client.IMqttToken token) {
                log.debug("MQTT v5 消息发送完成: clientId={}, messageId={}", properties.getOutbound().getClientId(), token.getMessageId());
            }

            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                outboundConnected = true;
                log.info("MQTT v5 出站连接完成: reconnect={}, serverURI={}", reconnect, serverURI);
            }

            @Override
            public void authPacketArrived(int reasonCode, MqttProperties properties) {
                log.debug("MQTT v5 出站认证包到达: reasonCode={}", reasonCode);
            }
        });
    }

    private static MqttAsyncClient createInboundClient(MqttModuleProperties properties) throws Exception {
        if (!properties.getInbound().isEnabled()) {
            return null;
        }
        return new MqttAsyncClient(properties.getConnection().getUris()[0], properties.getInbound().getClientId());
    }

    private static MqttAsyncClient createOutboundClient(MqttModuleProperties properties) throws Exception {
        if (!properties.getOutbound().isEnabled()) {
            return null;
        }
        return new MqttAsyncClient(properties.getConnection().getUris()[0], properties.getOutbound().getClientId());
    }

    private static MqttConnectionOptions buildOptions(MqttModuleProperties properties) {
        MqttConnectionOptions options = new MqttConnectionOptions();
        options.setServerURIs(properties.getConnection().getUris());
        options.setCleanStart(properties.getConnection().isCleanSession());
        options.setAutomaticReconnect(properties.getConnection().isAutomaticReconnect());
        options.setConnectionTimeout(properties.getConnection().getConnectionTimeout());
        options.setKeepAliveInterval(properties.getConnection().getKeepAliveInterval());
        options.setMaxReconnectDelay(properties.getConnection().getMaxReconnectDelay());
        if (properties.getConnection().getUsername() != null && !properties.getConnection().getUsername().isBlank()) {
            options.setUserName(properties.getConnection().getUsername());
        }
        if (properties.getConnection().getPassword() != null) {
            options.setPassword(properties.getConnection().getPassword().getBytes(StandardCharsets.UTF_8));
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

    private MqttProperties toV5Properties(Map<String, Object> metadata) {
        MqttProperties properties = new MqttProperties();
        if (metadata == null || metadata.isEmpty()) {
            return properties;
        }
        java.util.ArrayList<UserProperty> userProperties = new java.util.ArrayList<>();
        for (Map.Entry<String, Object> entry : metadata.entrySet()) {
            userProperties.add(new UserProperty(entry.getKey(), String.valueOf(entry.getValue())));
        }
        // 这里统一转字符串，避免 metadata 值类型五花八门导致 user properties 不可预期。
        properties.setUserProperties(userProperties);
        return properties;
    }

    private Map<String, Object> fromV5Properties(MqttProperties properties) {
        Map<String, Object> mapped = new LinkedHashMap<>();
        if (properties == null) {
            return mapped;
        }
        if (properties.getContentType() != null) {
            mapped.put("contentType", properties.getContentType());
        }
        if (properties.getResponseTopic() != null) {
            mapped.put("responseTopic", properties.getResponseTopic());
        }
        if (properties.getUserProperties() != null) {
            for (UserProperty userProperty : properties.getUserProperties()) {
                // 当前框架选择保留同名 key 的最终可见值，简化业务侧读取语义。
                mapped.put(userProperty.getKey(), userProperty.getValue());
            }
        }
        return mapped;
    }
}
