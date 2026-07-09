package org.dw.mqtt.v5.config;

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
import org.dw.mqtt.v5.api.MqttV5BusinessProtocolAdapter;
import org.dw.mqtt.v5.api.MqttV5InboundInterceptor;
import org.dw.mqtt.v5.api.MqttV5ProtocolMessageHandler;
import org.dw.mqtt.v5.api.MqttV5RawClient;
import org.dw.mqtt.v5.dispatch.MqttV5DefaultInboundFailureHandler;
import org.dw.mqtt.v5.dispatch.MqttV5InboundDispatchService;
import org.dw.mqtt.v5.dispatch.MqttV5InboundFailureHandler;
import org.dw.mqtt.v5.dispatch.MqttV5ProtocolAdapterRegistry;
import org.dw.mqtt.v5.dispatch.MqttV5ProtocolGateway;
import org.dw.mqtt.v5.dispatch.MqttV5ProtocolMessageHandlerRegistry;
import org.dw.mqtt.v5.dispatch.MqttV5TransportLifecycle;
import org.dw.mqtt.v5.interceptor.MqttV5LoggingInterceptor;
import org.dw.mqtt.v5.interceptor.MqttV5PayloadValidationInterceptor;
import org.dw.mqtt.v5.interceptor.MqttV5RateLimitInterceptor;
import org.dw.mqtt.v5.transport.paho.MqttV5PahoRawClient;

/**
 * MQTT V5 自动配置。
 */
@AutoConfiguration
@EnableConfigurationProperties(MqttV5Properties.class)
public class MqttV5AutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    public MqttV5PropertiesValidator mqttV5PropertiesValidator(MqttV5Properties properties) {
        return new MqttV5PropertiesValidator(properties);
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttV5ExceptionTranslator")
    public MqttExceptionTranslator mqttV5ExceptionTranslator() {
        return new DefaultMqttExceptionTranslator();
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttV5LoggingInterceptor")
    public MqttV5InboundInterceptor mqttV5LoggingInterceptor() {
        return new MqttV5LoggingInterceptor();
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttV5PayloadValidationInterceptor")
    public MqttV5InboundInterceptor mqttV5PayloadValidationInterceptor(MqttV5Properties properties) {
        return new MqttV5PayloadValidationInterceptor(properties);
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttV5RateLimitInterceptor")
    public MqttV5InboundInterceptor mqttV5RateLimitInterceptor(MqttV5Properties properties) {
        return new MqttV5RateLimitInterceptor(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV5ProtocolAdapterRegistry mqttV5ProtocolAdapterRegistry(ObjectProvider<MqttV5BusinessProtocolAdapter<?>> adapters) {
        return new MqttV5ProtocolAdapterRegistry(adapters.orderedStream().toList());
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV5ProtocolMessageHandlerRegistry mqttV5ProtocolMessageHandlerRegistry(ObjectProvider<MqttV5ProtocolMessageHandler<?>> handlers) {
        return new MqttV5ProtocolMessageHandlerRegistry(handlers.orderedStream().toList());
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV5InboundFailureHandler mqttV5InboundFailureHandler(ApplicationEventPublisher eventPublisher) {
        return new MqttV5DefaultInboundFailureHandler(eventPublisher);
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV5InboundDispatchService mqttV5InboundDispatchService(MqttV5ProtocolAdapterRegistry adapterRegistry,
                                                                           MqttV5ProtocolMessageHandlerRegistry handlerRegistry,
                                                                           ObjectProvider<MqttV5InboundInterceptor> interceptors,
                                                                           MqttV5InboundFailureHandler failureHandler) {
        List<MqttV5InboundInterceptor> interceptorList = new ArrayList<>(interceptors.orderedStream().toList());
        return new MqttV5InboundDispatchService(adapterRegistry, handlerRegistry, interceptorList, failureHandler);
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV5RawClient mqttV5RawClient(MqttV5Properties properties,
                                    MqttV5InboundDispatchService inboundDispatchService,
                                    MqttExceptionTranslator exceptionTranslator) throws Exception {
        return new MqttV5PahoRawClient(properties, inboundDispatchService, exceptionTranslator);
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV5ProtocolGateway mqttV5ProtocolGateway(MqttV5ProtocolAdapterRegistry adapterRegistry, MqttV5RawClient rawClient) {
        return new MqttV5ProtocolGateway(adapterRegistry, rawClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttV5TransportLifecycle mqttV5TransportLifecycle(MqttV5RawClient rawClient, MqttV5Properties properties) {
        return new MqttV5TransportLifecycle(rawClient, properties);
    }
}
