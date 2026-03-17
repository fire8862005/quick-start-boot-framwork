package org.dw.mqtt.transport.spring.integration.v3.config;

import org.dw.mqtt.config.MqttCoreAutoConfiguration;
import org.dw.mqtt.config.MqttModuleProperties;
import org.dw.mqtt.dispatch.InboundFailureHandler;
import org.dw.mqtt.dispatch.InboundDispatchService;
import org.dw.mqtt.support.MqttExceptionTranslator;
import org.dw.mqtt.transport.MqttTransportAdapter;
import org.dw.mqtt.transport.spring.integration.v3.client.PahoV3MqttTransportClient;
import org.dw.mqtt.transport.spring.integration.v3.support.SpringIntegrationV3ErrorMessageHandler;
import org.dw.mqtt.transport.spring.integration.v3.support.SpringIntegrationV3InboundMessageHandler;
import org.dw.mqtt.transport.spring.integration.v3.support.PahoV3MqttExceptionTranslator;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.integration.dsl.MessageChannels;
import org.springframework.integration.config.EnableIntegration;
import org.springframework.integration.mqtt.core.Mqttv3ClientManager;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.outbound.MqttPahoMessageHandler;
import org.springframework.integration.mqtt.support.DefaultPahoMessageConverter;
import org.springframework.messaging.MessageChannel;
import org.springframework.util.StringUtils;

/**
 * Spring Integration MQTT v3 自动配置。
 * <p>
 * 这一层负责把 Spring Integration 的 adapter、channel、flow 和 error channel 组织起来，
 * 再对外暴露统一的 {@link MqttTransportAdapter}。
 */
@AutoConfiguration
@AutoConfigureAfter(MqttCoreAutoConfiguration.class)
@ConditionalOnClass(MqttAsyncClient.class)
@ConditionalOnProperty(name = "spring.mqtt.connection.protocol-version", havingValue = "v3", matchIfMissing = true)
@EnableIntegration
public class MqttV3AutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3ConnectionOptions")
    public MqttConnectOptions springIntegrationMqttV3ConnectionOptions(MqttModuleProperties properties) {
        MqttConnectOptions options = new MqttConnectOptions();
        options.setServerURIs(properties.getConnection().getUris());
        options.setCleanSession(properties.getConnection().isCleanSession());
        options.setAutomaticReconnect(properties.getConnection().isAutomaticReconnect());
        options.setConnectionTimeout(properties.getConnection().getConnectionTimeout());
        options.setKeepAliveInterval(properties.getConnection().getKeepAliveInterval());
        options.setMaxReconnectDelay(properties.getConnection().getMaxReconnectDelay());
        if (properties.getConnection().getUsername() != null && !properties.getConnection().getUsername().isBlank()) {
            options.setUserName(properties.getConnection().getUsername());
        }
        if (properties.getConnection().getPassword() != null) {
            options.setPassword(properties.getConnection().getPassword().toCharArray());
        }
        if (properties.getConnection().isSsl()) {
            java.util.Properties sslProperties = new java.util.Properties();
            if (properties.getConnection().getSslCertPath() != null
                    && !properties.getConnection().getSslCertPath().isBlank()) {
                sslProperties.setProperty("com.ibm.ssl.trustStore", properties.getConnection().getSslCertPath());
            }
            if (properties.getConnection().getSslCertPassword() != null
                    && !properties.getConnection().getSslCertPassword().isBlank()) {
                sslProperties.setProperty("com.ibm.ssl.trustStorePassword", properties.getConnection().getSslCertPassword());
            }
            options.setSSLProperties(sslProperties);
        }
        return options;
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3InboundClientManager")
    public Mqttv3ClientManager springIntegrationMqttV3InboundClientManager(MqttConnectOptions springIntegrationMqttV3ConnectionOptions,
                                                                           MqttModuleProperties properties) {
        return new Mqttv3ClientManager(springIntegrationMqttV3ConnectionOptions, properties.getInbound().getClientId());
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.outbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3OutboundClientManager")
    public Mqttv3ClientManager springIntegrationMqttV3OutboundClientManager(MqttConnectOptions springIntegrationMqttV3ConnectionOptions,
                                                                            MqttModuleProperties properties) {
        return new Mqttv3ClientManager(springIntegrationMqttV3ConnectionOptions, properties.getOutbound().getClientId());
    }

    @Bean
    @ConditionalOnMissingBean(MqttExceptionTranslator.class)
    public MqttExceptionTranslator mqttV3ExceptionTranslator() {
        return new PahoV3MqttExceptionTranslator();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3InboundChannel")
    public MessageChannel springIntegrationMqttV3InboundChannel() {
        // 直接通道即可满足“收到一条、同步转发一条”的桥接需求，不引入额外排队语义。
        return MessageChannels.direct().getObject();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3ErrorChannel")
    public MessageChannel springIntegrationMqttV3ErrorChannel() {
        // 错误通道使用发布订阅模型，方便后续追加额外监听器而不影响默认失败处理器。
        return MessageChannels.publishSubscribe().getObject();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public SpringIntegrationV3InboundMessageHandler springIntegrationMqttV3InboundMessageHandler(
            InboundDispatchService inboundDispatchService,
            MqttModuleProperties properties) {
        return new SpringIntegrationV3InboundMessageHandler(properties.getInbound().getClientId(), inboundDispatchService);
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public SpringIntegrationV3ErrorMessageHandler springIntegrationMqttV3ErrorMessageHandler(
            InboundFailureHandler inboundFailureHandler,
            MqttModuleProperties properties) {
        return new SpringIntegrationV3ErrorMessageHandler(properties.getInbound().getClientId(), inboundFailureHandler);
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3InboundAdapter")
    public MqttPahoMessageDrivenChannelAdapter springIntegrationMqttV3InboundAdapter(
            Mqttv3ClientManager springIntegrationMqttV3InboundClientManager,
            MqttModuleProperties properties,
            MessageChannel springIntegrationMqttV3InboundChannel,
            MessageChannel springIntegrationMqttV3ErrorChannel) {
        String[] topics = properties.getInbound().getSubscriptions().stream()
                .map(MqttModuleProperties.Subscription::getTopic)
                .toArray(String[]::new);
        MqttPahoMessageDrivenChannelAdapter adapter =
                new MqttPahoMessageDrivenChannelAdapter(springIntegrationMqttV3InboundClientManager, topics);
        DefaultPahoMessageConverter converter = new DefaultPahoMessageConverter();
        converter.setPayloadAsBytes(true);
        adapter.setConverter(converter);
        adapter.setQos(properties.getInbound().getSubscriptions().stream()
                .mapToInt(MqttModuleProperties.Subscription::getQos)
                .toArray());
        adapter.setOutputChannel(springIntegrationMqttV3InboundChannel);
        adapter.setErrorChannel(springIntegrationMqttV3ErrorChannel);
        // 生命周期统一交给 core 层的 MqttTransportLifecycle 管理，因此这里固定关闭 autoStartup。
        adapter.setAutoStartup(false);
        return adapter;
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3InboundDispatchFlow")
    public IntegrationFlow springIntegrationMqttV3InboundDispatchFlow(MessageChannel springIntegrationMqttV3InboundChannel,
                                                                      SpringIntegrationV3InboundMessageHandler springIntegrationMqttV3InboundMessageHandler) {
        return IntegrationFlow.from(springIntegrationMqttV3InboundChannel)
                .handle(springIntegrationMqttV3InboundMessageHandler)
                .get();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3ErrorFlow")
    public IntegrationFlow springIntegrationMqttV3ErrorFlow(MessageChannel springIntegrationMqttV3ErrorChannel,
                                                            SpringIntegrationV3ErrorMessageHandler springIntegrationMqttV3ErrorMessageHandler) {
        return IntegrationFlow.from(springIntegrationMqttV3ErrorChannel)
                .handle(springIntegrationMqttV3ErrorMessageHandler)
                .get();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.outbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3OutboundHandler")
    public MqttPahoMessageHandler springIntegrationMqttV3OutboundHandler(
            Mqttv3ClientManager springIntegrationMqttV3OutboundClientManager,
            MqttModuleProperties properties) {
        MqttPahoMessageHandler messageHandler = new MqttPahoMessageHandler(springIntegrationMqttV3OutboundClientManager);
        if (StringUtils.hasText(properties.getOutbound().getDefaultTopic())) {
            messageHandler.setDefaultTopic(properties.getOutbound().getDefaultTopic());
        }
        messageHandler.setDefaultQos(properties.getOutbound().getDefaultQos());
        messageHandler.setDefaultRetained(properties.getOutbound().isRetained());
        messageHandler.setAsync(false);
        messageHandler.setConverter(new DefaultPahoMessageConverter());
        return messageHandler;
    }

    @Bean
    public MqttTransportAdapter mqttTransportAdapter(MqttModuleProperties properties,
                                                     ObjectProvider<MqttPahoMessageDrivenChannelAdapter> inboundAdapterProvider,
                                                     ObjectProvider<MqttPahoMessageHandler> outboundHandlerProvider,
                                                     MqttExceptionTranslator exceptionTranslator) {
        return new PahoV3MqttTransportClient(properties,
                inboundAdapterProvider.getIfAvailable(),
                outboundHandlerProvider.getIfAvailable(),
                exceptionTranslator);
    }
}
