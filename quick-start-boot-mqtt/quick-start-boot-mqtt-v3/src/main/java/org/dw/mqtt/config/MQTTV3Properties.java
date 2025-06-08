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
public class MQTTV3Properties extends MQTTProperties{

}