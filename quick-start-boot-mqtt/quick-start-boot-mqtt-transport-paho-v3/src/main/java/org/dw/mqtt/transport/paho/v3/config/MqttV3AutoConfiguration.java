package org.dw.mqtt.transport.paho.v3.config;

import org.dw.mqtt.config.MqttCoreAutoConfiguration;
import org.dw.mqtt.config.MqttModuleProperties;
import org.dw.mqtt.dispatch.InboundDispatchService;
import org.dw.mqtt.support.MqttExceptionTranslator;
import org.dw.mqtt.transport.MqttTransportAdapter;
import org.dw.mqtt.transport.paho.v3.client.PahoV3MqttTransportClient;
import org.dw.mqtt.transport.paho.v3.support.PahoV3MqttExceptionTranslator;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * MQTT v3 自动配置。
 * <p>
 * 当应用选择 `protocol-version=v3` 时，装配基于原生 Paho v3 客户端的 transport 实现。
 */
@AutoConfiguration
@AutoConfigureAfter(MqttCoreAutoConfiguration.class)
@ConditionalOnClass(MqttAsyncClient.class)
@ConditionalOnProperty(name = "spring.mqtt.connection.protocol-version", havingValue = "v3", matchIfMissing = true)
public class MqttV3AutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(MqttExceptionTranslator.class)
    public MqttExceptionTranslator mqttV3ExceptionTranslator() {
        // 允许上层覆盖默认翻译器，但默认仍保留 Paho v3 的 reasonCode 补充能力。
        return new PahoV3MqttExceptionTranslator();
    }

    @Bean
    public MqttTransportAdapter mqttTransportAdapter(MqttModuleProperties properties,
                                                     InboundDispatchService inboundDispatchService,
                                                     MqttExceptionTranslator exceptionTranslator) throws Exception {
        // core 层只认 transport SPI，不感知这里具体是 Paho 直连实现。
        return new PahoV3MqttTransportClient(properties, inboundDispatchService, exceptionTranslator);
    }
}
