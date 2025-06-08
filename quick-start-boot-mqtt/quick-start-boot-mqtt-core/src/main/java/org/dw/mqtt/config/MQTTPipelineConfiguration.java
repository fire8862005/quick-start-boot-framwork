package org.dw.mqtt.config;

import org.dw.mqtt.converter.DataConverter;
import org.dw.mqtt.converter.JsonDataConverter;
import org.dw.mqtt.handler.MQTTPipeline;
import org.dw.mqtt.handler.impl.LoggingHandler;
import org.dw.mqtt.handler.impl.MessageConverterHandler;
import org.dw.mqtt.handler.impl.MessageValidatorHandler;
import org.dw.mqtt.handler.impl.RateLimiterHandler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MQTT 处理管道配置
 */
@Configuration
@EnableConfigurationProperties(MQTTProperties.class)
public class MQTTPipelineConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public DataConverter dataConverter() {
        return new JsonDataConverter();
    }

    @Bean
    @ConditionalOnMissingBean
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
} 