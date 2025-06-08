package org.dw.mqtt.factory;


import java.util.concurrent.ExecutionException;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;

import org.dw.mqtt.MqttClientDisconnectListener;
import org.dw.mqtt.client.MQTTClient;
import org.dw.mqtt.client.MQTTV3Client;
import org.dw.mqtt.config.MQTTV3Properties;
import org.dw.mqtt.handler.MQTTPipeline;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.annotation.Nonnull;

/**
 * <p>MQTTV3ClientFactory .
 *
 * <p>change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2025/5/28    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2025/5/28 16:11
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */

public class MQTTV3ClientFactory implements MQTTClientFactory, MqttClientDisconnectListener {
    private static final Logger log = LoggerFactory.getLogger(MQTTV3ClientFactory.class);
    private final Cache<String, MQTTClient> clientCache;
    private final MQTTV3Properties mqttv3Properties;
    private final MqttConnectOptions mqttConnectOptions;
    private final MQTTPipeline pipeline;

    public MQTTV3ClientFactory(MQTTV3Properties mqttv3Properties,MqttConnectOptions mqttConnectOptions
            ,MQTTPipeline pipeline) {
        this.mqttv3Properties = mqttv3Properties;
        this.mqttConnectOptions = mqttConnectOptions;
        this.pipeline = pipeline;
        // 创建 Guava 缓存，设置最大容量
        this.clientCache = CacheBuilder.newBuilder()
                .maximumSize(mqttv3Properties.getMaxClientSize())
                .build(new CacheLoader<>() {
                    @Override
                    public MQTTClient load(@Nonnull String key) throws Exception {
                        return createClient(key);
                    }
                });
    }
    @Override
    public MQTTClient getMQTTClient(String clientId) throws ExecutionException {
        return clientCache.get(clientId,() -> createClient(clientId));
    }

    private MQTTClient createClient(String clientId) throws MqttException {
        MQTTV3Client mqttv3Client = new MQTTV3Client(mqttConnectOptions, clientId, mqttv3Properties.getBrokerUrl()
                , mqttv3Properties.getQos(), mqttv3Properties.isRetained());
        mqttv3Client.setPipeline(pipeline);
        mqttv3Client.setDisconnectListener(this);  // 设置断开连接监听器
        return mqttv3Client;
    }

    @Override
    public void onClientDisconnected(String clientId) {
        log.info("Client {} has been disconnected. Removing from cache.", clientId);
        // 从缓存中移除
        clientCache.invalidate(clientId);
    }
}
