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
 * <p>
 * 这一层只负责组装“与具体客户端无关”的通用能力：
 * 配置校验、默认拦截器、协议路由、入站分发、统一发送出口和生命周期管理。
 * 具体使用 Paho 还是 Spring Integration，由下层 transport 模块提供唯一的
 * {@link MqttTransportAdapter} 实现接入。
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
        // 拦截器统一按 order 排序后交给分发服务，
        // 保证日志、载荷校验、限流等默认能力在所有 transport 下顺序一致。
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
            // 当前设计明确要求“一个应用只装配一套 transport 实现”，
            // 否则原始发送和生命周期控制就会失去唯一语义。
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
