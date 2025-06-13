package org.dw.mqtt.config;

import org.dw.mqtt.converter.DataConverter;
import org.dw.mqtt.converter.JsonDataConverter;
import org.dw.mqtt.factory.MQTTV3ClientFactory;
import org.dw.mqtt.handler.MQTTPipeline;
import org.dw.mqtt.handler.impl.LoggingHandler;
import org.dw.mqtt.handler.impl.MessageConverterHandler;
import org.dw.mqtt.handler.impl.MessageValidatorHandler;
import org.dw.mqtt.handler.impl.RateLimiterHandler;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * MQTT v3.1.1 自动配置类
 */
@AutoConfiguration
@EnableConfigurationProperties(MQTTProperties.class)
public class MQTTV3AutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "dataConverter")
    public DataConverter dataConverter() {
        return new JsonDataConverter();
    }

    @Bean
    @ConditionalOnMissingBean(MqttConnectOptions.class)
    public MqttConnectOptions mqttConnectOptions(MQTTProperties properties) {
        MqttConnectOptions options = new MqttConnectOptions();
        options.setUserName(properties.getUsername());
        options.setPassword(properties.getPassword().toCharArray());
        // 设置连接超时时间
        options.setConnectionTimeout(properties.getConnectionTimeout());
        options.setKeepAliveInterval(properties.getKeepAliveInterval());
        options.setAutomaticReconnect(properties.isAutomaticReconnect());
        options.setCleanSession(properties.isCleanSession());
        options.setMaxReconnectDelay(properties.getMaxReconnectDelay());
        return options;
    }

    @Bean
    @ConditionalOnMissingBean(MQTTPipeline.class)
    public MQTTPipeline mqttPipeline(DataConverter dataConverter, MQTTProperties properties) {
        return new MQTTPipeline()
                .addHandler(new LoggingHandler())
                .addHandler(new MessageValidatorHandler(
                        properties.getMaxPayloadSize(),
                        properties.getAllowedTopics()
                ))
                .addHandler(new RateLimiterHandler(properties.getMaxMessagesPerSecond()))
                .addHandler(new MessageConverterHandler(dataConverter));
    }

    @Bean
    public MQTTV3ClientFactory mqttv3ClientFactory(MqttConnectOptions mqttConnectOptions, MQTTPipeline pipeline
            , MQTTProperties properties) {
        return new MQTTV3ClientFactory(properties,mqttConnectOptions,pipeline);
    }
}