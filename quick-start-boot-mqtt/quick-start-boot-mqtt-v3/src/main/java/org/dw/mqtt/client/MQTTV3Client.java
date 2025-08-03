package org.dw.mqtt.client;

import org.dw.mqtt.MqttClientDisconnectListener;
import org.dw.mqtt.message.MQTTMessage;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import lombok.Getter;
import lombok.Setter;
import quick.start.boot.core.support.ChainHandlerContainer;

/**
 * MQTT v3.1.1 客户端实现
 */
public class MQTTV3Client implements MQTTClient {
    
    private static final Logger log = LoggerFactory.getLogger(MQTTV3Client.class);

    @Setter
    @Getter
    private MqttClientDisconnectListener disconnectListener;

    private volatile boolean connected = true;
    private final MqttConnectOptions mqttConnectOptions;
    private final MqttAsyncClient mqttClient;
    private final String brokerUrl;
    private final int qos;
    private final boolean retained;
    private final String clientId;
    private final ChainHandlerContainer<MQTTMessage> chainHandlerContainer;



    public MQTTV3Client(MqttConnectOptions mqttConnectOptions, String clientId, String brokerUrl
            , int qos, boolean retained, ChainHandlerContainer<MQTTMessage> chainHandlerContainer) throws MqttException {
        this.mqttConnectOptions = mqttConnectOptions;
        this.clientId = clientId;
        this.brokerUrl = brokerUrl;
        this.qos = qos;
        this.retained = retained;
        this.chainHandlerContainer = chainHandlerContainer;
        this.mqttClient = new MqttAsyncClient(this.brokerUrl, this.clientId, new MemoryPersistence());
        log.info("MQTT client created with brokerUrl: {}, clientId: {}, qos: {}, retained: {}", this.brokerUrl, this.clientId, this.qos, this.retained);
    }

    @Override
    public void connect() throws Exception {
        if (mqttClient.isConnected()) {
            log.warn("Client {} is already connected", clientId);
            return;
        }
        this.mqttClient.setCallback(new MqttCallbackExtended() {
            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                // 客户端连接完成
                connected = true;
                log.info("MQTT client {} reconnected: {}", clientId, reconnect);
            }

            @Override
            public void connectionLost(Throwable cause) {
                log.error("Connection lost for client {}", clientId, cause);
                connected = false;
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) {
                try {
                    MQTTMessage mqttMessage = MQTTMessage.binaryMessage(topic, message.getPayload());
                    chainHandlerContainer.perform("MQTTV3", mqttMessage);
                } catch (Exception e) {
                    log.error("Error processing message", e);
                }
            }

            @Override
            public void deliveryComplete(IMqttDeliveryToken token) {
                // 消息发送完成
            }
        });

        this.mqttClient.connect(this.mqttConnectOptions).waitForCompletion();
        log.info("Connected to MQTT broker: {}", this.brokerUrl);
    }

    @Override
    public void disconnect() {
        try {
            if (mqttClient != null && mqttClient.isConnected()) {
                mqttClient.disconnect().waitForCompletion();
                connected = false;
                log.info("Disconnected from MQTT broker");
                if (disconnectListener != null) {
                    disconnectListener.onClientDisconnected(mqttClient.getClientId());
                }
            }
        } catch (MqttException e) {
            log.error("Error disconnecting client", e);
        }


    }

    @Override
    public void publish(MQTTMessage message) {
        publish(message.getTopic(),message.getPayload(),this.qos,this.retained);
    }

    @Override
    public void publish(String topic, byte[] payload) {
        publish(topic,payload,this.qos,this.retained);
    }

    @Override
    public void publish(String topic, byte[] payload, int qos) {
        publish(topic,payload,this.qos,this.retained);
    }

    @Override
    public void publish(String topic, byte[] payload, int qos, boolean retain) {
        if (mqttClient == null || !mqttClient.isConnected()) {
            throw new IllegalStateException("MQTT client is not connected");
        }
        try {
            MqttMessage message = new MqttMessage(payload);
            message.setQos(qos);
            message.setRetained(retain);
            mqttClient.publish(topic, message);
        } catch (MqttException e) {
            log.error("Failed to publish message to topic: {}", topic, e);
            throw new RuntimeException("Failed to publish message", e);
        }
    }

    @Override
    public void subscribe(String topic) {
        subscribe(topic,0);
    }

    @Override
    public void subscribe(String topic, int qos) {
        if (mqttClient == null || !mqttClient.isConnected()) {
            throw new IllegalStateException("MQTT client is not connected");
        }
        try {
            mqttClient.subscribe(topic, qos);
            log.info("Subscribed to topic: {} with QoS: {}", topic, qos);
        } catch (MqttException e) {
            log.error("Failed to subscribe to topic: {}", topic, e);
            throw new RuntimeException("Failed to subscribe to topic", e);
        }
    }

    @Override
    public void unsubscribe(String topic) {
        subscribe(topic,this.qos);
    }

    @Override
    public boolean isConnected() {
        return mqttClient != null && connected && mqttClient.isConnected();
    }

}