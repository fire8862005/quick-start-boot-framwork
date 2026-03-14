package org.dw.mqtt.spring.integration.v3.config;

import org.dw.mqtt.spring.integration.api.gateway.MqttTransportClient;
import org.dw.mqtt.spring.integration.api.gateway.ProtocolGateway;
import org.dw.mqtt.spring.integration.config.MqttCoreAutoConfiguration;
import org.dw.mqtt.spring.integration.config.SpringIntegrationMqttProperties;
import org.dw.mqtt.spring.integration.dispatch.DefaultProtocolGateway;
import org.dw.mqtt.spring.integration.dispatch.InboundFailureHandler;
import org.dw.mqtt.spring.integration.dispatch.InboundDispatchService;
import org.dw.mqtt.spring.integration.dispatch.MqttTransportLifecycle;
import org.dw.mqtt.spring.integration.dispatch.ProtocolAdapterRegistry;
import org.dw.mqtt.spring.integration.support.MqttExceptionTranslator;
import org.dw.mqtt.spring.integration.v3.client.PahoV3MqttTransportClient;
import org.dw.mqtt.spring.integration.v3.support.SpringIntegrationV3ErrorMessageHandler;
import org.dw.mqtt.spring.integration.v3.support.SpringIntegrationV3InboundMessageHandler;
import org.dw.mqtt.spring.integration.v3.support.PahoV3MqttExceptionTranslator;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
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
 * MQTT v3 自动配置。
 */
@AutoConfiguration
@AutoConfigureAfter(MqttCoreAutoConfiguration.class)
@ConditionalOnClass(MqttAsyncClient.class)
@ConditionalOnProperty(name = "spring.integration.mqtt.connection.protocol-version", havingValue = "v3", matchIfMissing = true)
@EnableIntegration
public class MqttV3AutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3ConnectionOptions")
    public MqttConnectOptions springIntegrationMqttV3ConnectionOptions(SpringIntegrationMqttProperties properties) {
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
    @ConditionalOnProperty(prefix = "spring.integration.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3InboundClientManager")
    public Mqttv3ClientManager springIntegrationMqttV3InboundClientManager(MqttConnectOptions springIntegrationMqttV3ConnectionOptions,
                                                                           SpringIntegrationMqttProperties properties) {
        return new Mqttv3ClientManager(springIntegrationMqttV3ConnectionOptions, properties.getInbound().getClientId());
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.integration.mqtt.outbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3OutboundClientManager")
    public Mqttv3ClientManager springIntegrationMqttV3OutboundClientManager(MqttConnectOptions springIntegrationMqttV3ConnectionOptions,
                                                                            SpringIntegrationMqttProperties properties) {
        return new Mqttv3ClientManager(springIntegrationMqttV3ConnectionOptions, properties.getOutbound().getClientId());
    }

    @Bean
    @ConditionalOnMissingBean(MqttExceptionTranslator.class)
    public MqttExceptionTranslator mqttV3ExceptionTranslator() {
        return new PahoV3MqttExceptionTranslator();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.integration.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3InboundChannel")
    public MessageChannel springIntegrationMqttV3InboundChannel() {
        return MessageChannels.direct().getObject();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.integration.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3ErrorChannel")
    public MessageChannel springIntegrationMqttV3ErrorChannel() {
        return MessageChannels.publishSubscribe().getObject();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.integration.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public SpringIntegrationV3InboundMessageHandler springIntegrationMqttV3InboundMessageHandler(
            InboundDispatchService inboundDispatchService,
            SpringIntegrationMqttProperties properties) {
        return new SpringIntegrationV3InboundMessageHandler(properties.getInbound().getClientId(), inboundDispatchService);
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.integration.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public SpringIntegrationV3ErrorMessageHandler springIntegrationMqttV3ErrorMessageHandler(
            InboundFailureHandler inboundFailureHandler,
            SpringIntegrationMqttProperties properties) {
        return new SpringIntegrationV3ErrorMessageHandler(properties.getInbound().getClientId(), inboundFailureHandler);
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.integration.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3InboundAdapter")
    public MqttPahoMessageDrivenChannelAdapter springIntegrationMqttV3InboundAdapter(
            Mqttv3ClientManager springIntegrationMqttV3InboundClientManager,
            SpringIntegrationMqttProperties properties,
            MessageChannel springIntegrationMqttV3InboundChannel,
            MessageChannel springIntegrationMqttV3ErrorChannel) {
        String[] topics = properties.getInbound().getSubscriptions().stream()
                .map(SpringIntegrationMqttProperties.Subscription::getTopic)
                .toArray(String[]::new);
        MqttPahoMessageDrivenChannelAdapter adapter =
                new MqttPahoMessageDrivenChannelAdapter(springIntegrationMqttV3InboundClientManager, topics);
        DefaultPahoMessageConverter converter = new DefaultPahoMessageConverter();
        converter.setPayloadAsBytes(true);
        adapter.setConverter(converter);
        adapter.setQos(properties.getInbound().getSubscriptions().stream()
                .mapToInt(SpringIntegrationMqttProperties.Subscription::getQos)
                .toArray());
        adapter.setOutputChannel(springIntegrationMqttV3InboundChannel);
        adapter.setErrorChannel(springIntegrationMqttV3ErrorChannel);
        adapter.setAutoStartup(false);
        return adapter;
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.integration.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3InboundDispatchFlow")
    public IntegrationFlow springIntegrationMqttV3InboundDispatchFlow(MessageChannel springIntegrationMqttV3InboundChannel,
                                                                      SpringIntegrationV3InboundMessageHandler springIntegrationMqttV3InboundMessageHandler) {
        return IntegrationFlow.from(springIntegrationMqttV3InboundChannel)
                .handle(springIntegrationMqttV3InboundMessageHandler)
                .get();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.integration.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3ErrorFlow")
    public IntegrationFlow springIntegrationMqttV3ErrorFlow(MessageChannel springIntegrationMqttV3ErrorChannel,
                                                            SpringIntegrationV3ErrorMessageHandler springIntegrationMqttV3ErrorMessageHandler) {
        return IntegrationFlow.from(springIntegrationMqttV3ErrorChannel)
                .handle(springIntegrationMqttV3ErrorMessageHandler)
                .get();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.integration.mqtt.outbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV3OutboundHandler")
    public MqttPahoMessageHandler springIntegrationMqttV3OutboundHandler(
            Mqttv3ClientManager springIntegrationMqttV3OutboundClientManager,
            SpringIntegrationMqttProperties properties) {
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
    @ConditionalOnMissingBean(MqttTransportClient.class)
    public MqttTransportClient mqttTransportClient(SpringIntegrationMqttProperties properties,
                                                   org.springframework.beans.factory.ObjectProvider<MqttPahoMessageDrivenChannelAdapter> inboundAdapterProvider,
                                                   org.springframework.beans.factory.ObjectProvider<MqttPahoMessageHandler> outboundHandlerProvider,
                                                   MqttExceptionTranslator exceptionTranslator) {
        return new PahoV3MqttTransportClient(properties,
                inboundAdapterProvider.getIfAvailable(),
                outboundHandlerProvider.getIfAvailable(),
                exceptionTranslator);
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
                                                         SpringIntegrationMqttProperties properties) {
        return new MqttTransportLifecycle(mqttTransportClient, properties);
    }
}
