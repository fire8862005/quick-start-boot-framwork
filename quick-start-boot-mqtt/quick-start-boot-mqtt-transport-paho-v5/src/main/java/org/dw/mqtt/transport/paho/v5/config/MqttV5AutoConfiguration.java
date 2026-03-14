package org.dw.mqtt.transport.paho.v5.config;

import org.dw.mqtt.config.MqttCoreAutoConfiguration;
import org.dw.mqtt.config.MqttModuleProperties;
import org.dw.mqtt.dispatch.InboundDispatchService;
import org.dw.mqtt.support.MqttExceptionTranslator;
import org.dw.mqtt.transport.MqttTransportAdapter;
import org.dw.mqtt.transport.paho.v5.client.PahoV5MqttTransportClient;
import org.dw.mqtt.transport.paho.v5.support.PahoV5MqttExceptionTranslator;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * MQTT v5 自动配置。
 */
@AutoConfiguration
@AutoConfigureAfter(MqttCoreAutoConfiguration.class)
@ConditionalOnClass(MqttAsyncClient.class)
@ConditionalOnProperty(name = "spring.mqtt.connection.protocol-version", havingValue = "v5")
public class MqttV5AutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(MqttExceptionTranslator.class)
    public MqttExceptionTranslator mqttV5ExceptionTranslator() {
        return new PahoV5MqttExceptionTranslator();
    }

    @Bean
    @ConditionalOnMissingBean(MqttTransportAdapter.class)
    public MqttTransportAdapter mqttTransportAdapter(MqttModuleProperties properties,
                                                     InboundDispatchService inboundDispatchService,
                                                     MqttExceptionTranslator exceptionTranslator) throws Exception {
        return new PahoV5MqttTransportClient(properties, inboundDispatchService, exceptionTranslator);
    }
}
