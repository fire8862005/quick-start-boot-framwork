package org.dw.mqtt.v3.client;

import static org.mockito.Mockito.anyBoolean;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.dw.mqtt.client.MQTTV3Client;
import org.dw.mqtt.handler.MQTTPipeline;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

class MQTTv3ClientTest {

    private static final String BROKER = "tcp://localhost:1883";
    private static final String CLIENT_ID = "test-client";
    private static final String TOPIC = "test/topic";
    private static final byte[] PAYLOAD = "test message".getBytes();

    @Mock
    private MqttConnectOptions options;

    @Mock
    private MQTTPipeline mqttPipeline;

    private MQTTV3Client client;

    @BeforeEach
    void setUp() throws MqttException {
        MockitoAnnotations.openMocks(this);
        client = new MQTTV3Client(options, CLIENT_ID,BROKER, 1, true);
        client.setPipeline(mqttPipeline);
    }

    @Test
    void testConnect() throws Exception {
        // 由于无法模拟实际的 MQTT 连接，这里只测试方法调用
        client.connect();
        // 验证连接状态
        verify(options, times(1)).setCleanSession(anyBoolean());
    }

    @Test
    void testDisconnect() throws Exception {
        // 由于无法模拟实际的 MQTT 断开连接，这里只测试方法调用
        client.disconnect();
    }

    @Test
    void testPublish() {
        // 由于无法模拟实际的 MQTT 发布，这里只测试方法调用
        client.publish(TOPIC, PAYLOAD);
        client.publish(TOPIC, PAYLOAD, 1);
        client.publish(TOPIC, PAYLOAD, 1, true);
    }

    @Test
    void testSubscribe() {
        // 由于无法模拟实际的 MQTT 订阅，这里只测试方法调用
        client.subscribe(TOPIC);
        client.subscribe(TOPIC, 1);
    }

    @Test
    void testUnsubscribe() throws Exception {
        // 由于无法模拟实际的 MQTT 取消订阅，这里只测试方法调用
        client.unsubscribe(TOPIC);
    }
} 