package org.dw.mqtt.v3.config;

import java.util.ArrayList;
import java.util.List;
import org.dw.mqtt.common.support.DefaultMqttExceptionTranslator;
import org.dw.mqtt.common.support.MqttExceptionTranslator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.dw.mqtt.v3.api.MqttV3BusinessProtocolAdapter;
import org.dw.mqtt.v3.api.MqttV3InboundInterceptor;
import org.dw.mqtt.v3.api.MqttV3ProtocolMessageHandler;
import org.dw.mqtt.v3.api.MqttV3RawClient;
import org.dw.mqtt.v3.dispatch.MqttV3DefaultInboundFailureHandler;
import org.dw.mqtt.v3.dispatch.MqttV3InboundDispatchService;
import org.dw.mqtt.v3.dispatch.MqttV3InboundFailureHandler;
import org.dw.mqtt.v3.dispatch.MqttV3ProtocolAdapterRegistry;
import org.dw.mqtt.v3.dispatch.MqttV3ProtocolGateway;
import org.dw.mqtt.v3.dispatch.MqttV3ProtocolMessageHandlerRegistry;
import org.dw.mqtt.v3.dispatch.MqttV3TransportLifecycle;
import org.dw.mqtt.v3.interceptor.MqttV3LoggingInterceptor;
import org.dw.mqtt.v3.interceptor.MqttV3PayloadValidationInterceptor;
import org.dw.mqtt.v3.interceptor.MqttV3RateLimitInterceptor;
import org.dw.mqtt.v3.transport.paho.MqttV3PahoRawClient;

/**
 * MQTT V3 自动配置。
 */
@AutoConfiguration
@EnableConfigurationProperties(MqttV3Properties.class)
public class MqttV3AutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    public MqttV3PropertiesValidator mqttV3PropertiesValidator(MqttV3Properties properties) {
        return new MqttV3PropertiesValidator(properties);
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttV3ExceptionTranslator")
    public MqttExceptionTranslator mqttV3ExceptionTranslator() {
        return new DefaultMqttExceptionTranslator();
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttV3LoggingInterceptor")
    public MqttV3InboundInterceptor mqttV3LoggingInterceptor() {
        return new MqttV3LoggingInterceptor();
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttV3PayloadValidationInterceptor")
    public MqttV3InboundInterceptor mqttV3PayloadValidationInterceptor(MqttV3Properties properties) {
        return new MqttV3PayloadValidationInterceptor(properties);
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttV3RateLimitInterceptor")
    public MqttV3InboundInterceptor mqttV3RateLimitInterceptor(MqttV3Properties properties) {
        return new MqttV3RateLimitInterceptor(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV3ProtocolAdapterRegistry mqttV3ProtocolAdapterRegistry(ObjectProvider<MqttV3BusinessProtocolAdapter<?>> adapters) {
        return new MqttV3ProtocolAdapterRegistry(adapters.orderedStream().toList());
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV3ProtocolMessageHandlerRegistry mqttV3ProtocolMessageHandlerRegistry(ObjectProvider<MqttV3ProtocolMessageHandler<?>> handlers) {
        return new MqttV3ProtocolMessageHandlerRegistry(handlers.orderedStream().toList());
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV3InboundFailureHandler mqttV3InboundFailureHandler(ApplicationEventPublisher eventPublisher) {
        return new MqttV3DefaultInboundFailureHandler(eventPublisher);
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV3InboundDispatchService mqttV3InboundDispatchService(MqttV3ProtocolAdapterRegistry adapterRegistry,
                                                                           MqttV3ProtocolMessageHandlerRegistry handlerRegistry,
                                                                           ObjectProvider<MqttV3InboundInterceptor> interceptors,
                                                                           MqttV3InboundFailureHandler failureHandler) {
        List<MqttV3InboundInterceptor> interceptorList = new ArrayList<>(interceptors.orderedStream().toList());
        return new MqttV3InboundDispatchService(adapterRegistry, handlerRegistry, interceptorList, failureHandler);
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV3RawClient mqttV3RawClient(MqttV3Properties properties,
                                    MqttV3InboundDispatchService inboundDispatchService,
                                    MqttExceptionTranslator exceptionTranslator) throws Exception {
        return new MqttV3PahoRawClient(properties, inboundDispatchService, exceptionTranslator);
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV3ProtocolGateway mqttV3ProtocolGateway(MqttV3ProtocolAdapterRegistry adapterRegistry, MqttV3RawClient rawClient) {
        return new MqttV3ProtocolGateway(adapterRegistry, rawClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV3TransportLifecycle mqttV3TransportLifecycle(MqttV3RawClient rawClient, MqttV3Properties properties) {
        return new MqttV3TransportLifecycle(rawClient, properties);
    }
}
