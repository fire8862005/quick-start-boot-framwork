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
 */
@AutoConfiguration
@AutoConfigureAfter(MqttCoreAutoConfiguration.class)
@ConditionalOnClass(MqttAsyncClient.class)
@ConditionalOnProperty(name = "spring.mqtt.connection.protocol-version", havingValue = "v3", matchIfMissing = true)
public class MqttV3AutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(MqttExceptionTranslator.class)
    public MqttExceptionTranslator mqttV3ExceptionTranslator() {
        return new PahoV3MqttExceptionTranslator();
    }

    @Bean
    @ConditionalOnMissingBean(MqttTransportAdapter.class)
    public MqttTransportAdapter mqttTransportAdapter(MqttModuleProperties properties,
                                                     InboundDispatchService inboundDispatchService,
                                                     MqttExceptionTranslator exceptionTranslator) throws Exception {
        return new PahoV3MqttTransportClient(properties, inboundDispatchService, exceptionTranslator);
    }
}
