package org.dw.mqtt.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dw.mqtt.api.gateway.MqttTransportClient;
import org.dw.mqtt.api.gateway.ProtocolGateway;
import org.dw.mqtt.api.spi.BusinessProtocolAdapter;
import org.dw.mqtt.api.spi.InboundInterceptor;
import org.dw.mqtt.api.spi.ProtocolMessageHandler;
import org.dw.mqtt.dispatch.DefaultInboundFailureHandler;
import org.dw.mqtt.dispatch.DefaultProtocolGateway;
import org.dw.mqtt.dispatch.InboundDispatchService;
import org.dw.mqtt.dispatch.InboundFailureHandler;
import org.dw.mqtt.dispatch.MqttTransportLifecycle;
import org.dw.mqtt.dispatch.ProtocolAdapterRegistry;
import org.dw.mqtt.dispatch.ProtocolMessageHandlerRegistry;
import org.dw.mqtt.exception.MqttConfigurationException;
import org.dw.mqtt.interceptor.LoggingInterceptor;
import org.dw.mqtt.interceptor.PayloadValidationInterceptor;
import org.dw.mqtt.interceptor.RateLimitInterceptor;
import org.dw.mqtt.transport.DefaultMqttTransportClient;
import org.dw.mqtt.transport.MqttTransportAdapter;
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
@EnableConfigurationProperties(MqttModuleProperties.class)
public class MqttCoreAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public MqttPropertiesValidator mqttPropertiesValidator(MqttModuleProperties properties) {
        return new MqttPropertiesValidator(properties);
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttLoggingInterceptor")
    public InboundInterceptor mqttLoggingInterceptor() {
        return new LoggingInterceptor();
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttPayloadValidationInterceptor")
    public InboundInterceptor mqttPayloadValidationInterceptor(MqttModuleProperties properties) {
        return new PayloadValidationInterceptor(properties);
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttRateLimitInterceptor")
    public InboundInterceptor mqttRateLimitInterceptor(MqttModuleProperties properties) {
        return new RateLimitInterceptor(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public ProtocolAdapterRegistry protocolAdapterRegistry(ObjectProvider<BusinessProtocolAdapter<?>> adapters,
                                                           MqttModuleProperties properties) {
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

    @Bean
    @ConditionalOnMissingBean
    public MqttTransportClient mqttTransportClient(ObjectProvider<MqttTransportAdapter> transportAdapters) {
        List<MqttTransportAdapter> adapters = transportAdapters.orderedStream().toList();
        if (adapters.isEmpty()) {
            throw new MqttConfigurationException("未检测到 MQTT 传输适配器，请至少引入一个传输实现模块");
        }
        if (adapters.size() > 1) {
            throw new MqttConfigurationException("检测到多个 MQTT 传输适配器，请只保留一个传输实现模块",
                    null,
                    Map.of("transportAdapters", adapters.stream().map(adapter -> adapter.getClass().getName()).toList()));
        }
        return new DefaultMqttTransportClient(adapters.get(0));
    }

    @Bean
    @ConditionalOnMissingBean
    public ProtocolGateway protocolGateway(ProtocolAdapterRegistry protocolAdapterRegistry,
                                           MqttTransportClient mqttTransportClient) {
        return new DefaultProtocolGateway(protocolAdapterRegistry, mqttTransportClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public MqttTransportLifecycle mqttTransportLifecycle(MqttTransportClient mqttTransportClient,
                                                         MqttModuleProperties properties) {
        return new MqttTransportLifecycle(mqttTransportClient, properties);
    }
}
