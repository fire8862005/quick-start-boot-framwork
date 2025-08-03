package org.dw.mqtt.config;

import org.dw.mqtt.converter.DataConverter;
import org.dw.mqtt.converter.JsonDataConverter;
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
} 