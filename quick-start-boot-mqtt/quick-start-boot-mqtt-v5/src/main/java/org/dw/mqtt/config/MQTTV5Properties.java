package org.dw.mqtt.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/**
 * MQTT 配置属性
 */
@Setter
@Getter
@ConfigurationProperties(prefix = "mqtt")
public class MQTTV5Properties extends MQTTProperties{

    /**
     * 最大重连延迟（毫秒）
     */
    private int maxReconnectDelay = 10000;


}