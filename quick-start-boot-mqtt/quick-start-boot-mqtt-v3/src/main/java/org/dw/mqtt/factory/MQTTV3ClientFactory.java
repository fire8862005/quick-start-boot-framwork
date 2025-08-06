package org.dw.mqtt.factory;


import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;

import org.dw.mqtt.MqttClientDisconnectListener;
import org.dw.mqtt.client.MQTTClient;
import org.dw.mqtt.client.MQTTV3Client;
import org.dw.mqtt.router.MQTTMessageRouter;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.annotation.Nonnull;
import quick.start.boot.core.config.MQTTProperties;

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
    private final MQTTProperties mqttProperties;
    private final MqttConnectOptions mqttConnectOptions;
    private final MQTTMessageRouter messageRouter;

    public MQTTV3ClientFactory(MQTTProperties mqttProperties, MqttConnectOptions mqttConnectOptions, MQTTMessageRouter messageRouter) {
        this.mqttProperties = mqttProperties;
        this.mqttConnectOptions = mqttConnectOptions;
        this.messageRouter = messageRouter;
        // 创建 Guava 缓存，设置最大容量
        this.clientCache = CacheBuilder.newBuilder()
                .maximumSize(mqttProperties.getMaxClientSize())
                // 下方监听器实现了此功能
                // .removalListener(notification -> {
                //     log.debug("Client removed from cache: {}", notification.getKey());
                //     if (notification.getValue() instanceof MQTTClient mqttClient) {
                //         try {
                //             mqttClient.disconnect();
                //         } catch (Exception e) {
                //             log.warn("Error disconnecting cached client: {}", e.getMessage());
                //         }
                //     }
                // })
                .build(new CacheLoader<>() {
                    @Override
                    public MQTTClient load(@Nonnull String key) throws Exception {
                        return createClient(key);
                    }
                });
    }
    
    @Override
    public MQTTClient getMQTTClient(String clientId) {
        return clientCache.getIfPresent(clientId);
    }

    private MQTTClient createClient(String clientId) throws MqttException {
        MQTTV3Client mqttv3Client = new MQTTV3Client(mqttConnectOptions, clientId, mqttProperties.getUris()[0]
                , mqttProperties.getQos(), mqttProperties.isRetained(), messageRouter);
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
