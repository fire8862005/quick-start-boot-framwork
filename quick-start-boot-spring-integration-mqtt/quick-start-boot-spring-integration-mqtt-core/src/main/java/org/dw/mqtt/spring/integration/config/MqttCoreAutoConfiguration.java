package org.dw.mqtt.spring.integration.config;

import java.util.ArrayList;
import java.util.List;

import org.dw.mqtt.spring.integration.api.spi.BusinessProtocolAdapter;
import org.dw.mqtt.spring.integration.api.spi.InboundInterceptor;
import org.dw.mqtt.spring.integration.api.spi.ProtocolMessageHandler;
import org.dw.mqtt.spring.integration.dispatch.DefaultInboundFailureHandler;
import org.dw.mqtt.spring.integration.dispatch.InboundDispatchService;
import org.dw.mqtt.spring.integration.dispatch.InboundFailureHandler;
import org.dw.mqtt.spring.integration.dispatch.ProtocolAdapterRegistry;
import org.dw.mqtt.spring.integration.dispatch.ProtocolMessageHandlerRegistry;
import org.dw.mqtt.spring.integration.interceptor.LoggingInterceptor;
import org.dw.mqtt.spring.integration.interceptor.PayloadValidationInterceptor;
import org.dw.mqtt.spring.integration.interceptor.RateLimitInterceptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;

/**
 * MQTT 核心自动配置。
 */
@AutoConfiguration
@EnableConfigurationProperties(SpringIntegrationMqttProperties.class)
public class MqttCoreAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public MqttPropertiesValidator mqttPropertiesValidator(SpringIntegrationMqttProperties properties) {
        return new MqttPropertiesValidator(properties);
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttLoggingInterceptor")
    public InboundInterceptor mqttLoggingInterceptor() {
        return new LoggingInterceptor();
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttPayloadValidationInterceptor")
    public InboundInterceptor mqttPayloadValidationInterceptor(SpringIntegrationMqttProperties properties) {
        return new PayloadValidationInterceptor(properties);
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttRateLimitInterceptor")
    public InboundInterceptor mqttRateLimitInterceptor(SpringIntegrationMqttProperties properties) {
        return new RateLimitInterceptor(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public ProtocolAdapterRegistry protocolAdapterRegistry(ObjectProvider<BusinessProtocolAdapter<?>> adapters,
                                                           SpringIntegrationMqttProperties properties) {
        return new ProtocolAdapterRegistry(adapters.orderedStream().toList(), properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public ProtocolMessageHandlerRegistry protocolMessageHandlerRegistry(
            ObjectProvider<ProtocolMessageHandler<?>> handlers) {
        return new ProtocolMessageHandlerRegistry(handlers.orderedStream().toList());
    }

    @Bean
    @ConditionalOnMissingBean
    public InboundFailureHandler inboundFailureHandler(ApplicationEventPublisher eventPublisher) {
        return new DefaultInboundFailureHandler(eventPublisher);
    }

    @Bean
    @ConditionalOnMissingBean
    public InboundDispatchService inboundDispatchService(ProtocolAdapterRegistry protocolAdapterRegistry,
                                                         ProtocolMessageHandlerRegistry protocolMessageHandlerRegistry,
                                                         ObjectProvider<InboundInterceptor> interceptors,
                                                         InboundFailureHandler inboundFailureHandler) {
        List<InboundInterceptor> interceptorList = new ArrayList<>(interceptors.orderedStream().toList());
        return new InboundDispatchService(protocolAdapterRegistry,
                protocolMessageHandlerRegistry,
                interceptorList,
                inboundFailureHandler);
    }
}
