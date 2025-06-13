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

    // 创建一个数据转换器
    @Bean
    @ConditionalOnMissingBean(name = "dataConverter")
    public DataConverter dataConverter() {
        return new JsonDataConverter();
    }

    // 创建一个MQTT处理管道
    @Bean
    @ConditionalOnMissingBean(MQTTPipeline.class)
    public MQTTPipeline mqttPipeline(DataConverter dataConverter, MQTTProperties properties) {
        return new MQTTPipeline()
            // 添加一个日志处理器
            .addHandler(new LoggingHandler())
            // 添加一个消息验证处理器
            .addHandler(new MessageValidatorHandler(
                properties.getMaxPayloadSize(),
                properties.getAllowedTopics()
            ))
            // 添加一个速率限制处理器
            .addHandler(new RateLimiterHandler(properties.getMaxMessagesPerSecond()))
            // 添加一个消息转换处理器
            .addHandler(new MessageConverterHandler(dataConverter));
    }
} 