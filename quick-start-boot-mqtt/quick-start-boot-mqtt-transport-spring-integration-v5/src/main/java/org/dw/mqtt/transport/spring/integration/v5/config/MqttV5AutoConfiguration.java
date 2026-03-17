package org.dw.mqtt.transport.spring.integration.v5.config;

import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.dw.mqtt.config.MqttCoreAutoConfiguration;
import org.dw.mqtt.config.MqttModuleProperties;
import org.dw.mqtt.dispatch.InboundDispatchService;
import org.dw.mqtt.dispatch.InboundFailureHandler;
import org.dw.mqtt.support.MqttExceptionTranslator;
import org.dw.mqtt.transport.MqttTransportAdapter;
import org.dw.mqtt.transport.spring.integration.v5.client.PahoV5MqttTransportClient;
import org.dw.mqtt.transport.spring.integration.v5.support.PahoV5MqttExceptionTranslator;
import org.dw.mqtt.transport.spring.integration.v5.support.SpringIntegrationV5ErrorMessageHandler;
import org.dw.mqtt.transport.spring.integration.v5.support.SpringIntegrationV5InboundMessageHandler;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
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
import org.springframework.integration.mqtt.core.Mqttv5ClientManager;
import org.springframework.integration.mqtt.inbound.Mqttv5PahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.outbound.Mqttv5PahoMessageHandler;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.converter.ByteArrayMessageConverter;
import org.springframework.util.StringUtils;

/**
 * Spring Integration MQTT v5 自动配置。
 * <p>
 * 负责把 v5 的 client manager、adapter、message handler 和 error flow 装配成统一 transport。
 */
@AutoConfiguration
@AutoConfigureAfter(MqttCoreAutoConfiguration.class)
@ConditionalOnClass(MqttAsyncClient.class)
@ConditionalOnProperty(name = "spring.mqtt.connection.protocol-version", havingValue = "v5")
@EnableIntegration
public class MqttV5AutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "springIntegrationMqttV5ConnectionOptions")
    public MqttConnectionOptions springIntegrationMqttV5ConnectionOptions(MqttModuleProperties properties) {
        MqttConnectionOptions options = new MqttConnectionOptions();
        options.setServerURIs(properties.getConnection().getUris());
        options.setCleanStart(properties.getConnection().isCleanSession());
        options.setAutomaticReconnect(properties.getConnection().isAutomaticReconnect());
        options.setConnectionTimeout(properties.getConnection().getConnectionTimeout());
        options.setKeepAliveInterval(properties.getConnection().getKeepAliveInterval());
        options.setMaxReconnectDelay(properties.getConnection().getMaxReconnectDelay());
        if (properties.getConnection().getUsername() != null && !properties.getConnection().getUsername().isBlank()) {
            options.setUserName(properties.getConnection().getUsername());
        }
        if (properties.getConnection().getPassword() != null) {
            options.setPassword(properties.getConnection().getPassword().getBytes(StandardCharsets.UTF_8));
        }
        if (properties.getConnection().isSsl()) {
            Properties sslProperties = new Properties();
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
    @ConditionalOnMissingBean(name = "springIntegrationMqttV5InboundClientManager")
    public Mqttv5ClientManager springIntegrationMqttV5InboundClientManager(MqttConnectionOptions springIntegrationMqttV5ConnectionOptions,
                                                                           MqttModuleProperties properties) {
        return new Mqttv5ClientManager(springIntegrationMqttV5ConnectionOptions, properties.getInbound().getClientId());
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.outbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV5OutboundClientManager")
    public Mqttv5ClientManager springIntegrationMqttV5OutboundClientManager(MqttConnectionOptions springIntegrationMqttV5ConnectionOptions,
                                                                            MqttModuleProperties properties) {
        return new Mqttv5ClientManager(springIntegrationMqttV5ConnectionOptions, properties.getOutbound().getClientId());
    }

    @Bean
    @ConditionalOnMissingBean(MqttExceptionTranslator.class)
    public MqttExceptionTranslator mqttV5ExceptionTranslator() {
        return new PahoV5MqttExceptionTranslator();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV5InboundChannel")
    public MessageChannel springIntegrationMqttV5InboundChannel() {
        // direct channel 足够承载“桥接后立即进入 dispatch”的同步链路。
        return MessageChannels.direct().getObject();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV5ErrorChannel")
    public MessageChannel springIntegrationMqttV5ErrorChannel() {
        // 发布订阅错误通道便于后续挂更多观测逻辑，而不影响默认失败处理。
        return MessageChannels.publishSubscribe().getObject();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public SpringIntegrationV5InboundMessageHandler springIntegrationMqttV5InboundMessageHandler(
            InboundDispatchService inboundDispatchService,
            MqttModuleProperties properties) {
        return new SpringIntegrationV5InboundMessageHandler(properties.getInbound().getClientId(), inboundDispatchService);
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public SpringIntegrationV5ErrorMessageHandler springIntegrationMqttV5ErrorMessageHandler(
            InboundFailureHandler inboundFailureHandler,
            MqttModuleProperties properties) {
        return new SpringIntegrationV5ErrorMessageHandler(properties.getInbound().getClientId(), inboundFailureHandler);
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV5InboundAdapter")
    public Mqttv5PahoMessageDrivenChannelAdapter springIntegrationMqttV5InboundAdapter(
            Mqttv5ClientManager springIntegrationMqttV5InboundClientManager,
            MqttModuleProperties properties,
            MessageChannel springIntegrationMqttV5InboundChannel,
            MessageChannel springIntegrationMqttV5ErrorChannel) {
        String[] topics = properties.getInbound().getSubscriptions().stream()
                .map(MqttModuleProperties.Subscription::getTopic)
                .toArray(String[]::new);
        Mqttv5PahoMessageDrivenChannelAdapter adapter =
                new Mqttv5PahoMessageDrivenChannelAdapter(springIntegrationMqttV5InboundClientManager, topics);
        adapter.setMessageConverter(new ByteArrayMessageConverter());
        adapter.setQos(properties.getInbound().getSubscriptions().stream()
                .mapToInt(MqttModuleProperties.Subscription::getQos)
                .toArray());
        adapter.setOutputChannel(springIntegrationMqttV5InboundChannel);
        adapter.setErrorChannel(springIntegrationMqttV5ErrorChannel);
        // 生命周期统一由 core 层控制，避免 Spring Integration 自己和 SmartLifecycle 重复启动。
        adapter.setAutoStartup(false);
        return adapter;
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV5InboundDispatchFlow")
    public IntegrationFlow springIntegrationMqttV5InboundDispatchFlow(MessageChannel springIntegrationMqttV5InboundChannel,
                                                                      SpringIntegrationV5InboundMessageHandler springIntegrationV5InboundMessageHandler) {
        return IntegrationFlow.from(springIntegrationMqttV5InboundChannel)
                .handle(springIntegrationV5InboundMessageHandler)
                .get();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.inbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV5ErrorFlow")
    public IntegrationFlow springIntegrationMqttV5ErrorFlow(MessageChannel springIntegrationMqttV5ErrorChannel,
                                                            SpringIntegrationV5ErrorMessageHandler springIntegrationV5ErrorMessageHandler) {
        return IntegrationFlow.from(springIntegrationMqttV5ErrorChannel)
                .handle(springIntegrationV5ErrorMessageHandler)
                .get();
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.mqtt.outbound", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "springIntegrationMqttV5OutboundHandler")
    public Mqttv5PahoMessageHandler springIntegrationMqttV5OutboundHandler(
            Mqttv5ClientManager springIntegrationMqttV5OutboundClientManager,
            MqttModuleProperties properties) {
        Mqttv5PahoMessageHandler messageHandler = new Mqttv5PahoMessageHandler(springIntegrationMqttV5OutboundClientManager);
        if (StringUtils.hasText(properties.getOutbound().getDefaultTopic())) {
            messageHandler.setDefaultTopic(properties.getOutbound().getDefaultTopic());
        }
        messageHandler.setDefaultQos(properties.getOutbound().getDefaultQos());
        messageHandler.setDefaultRetained(properties.getOutbound().isRetained());
        messageHandler.setAsync(false);
        messageHandler.setConverter(new ByteArrayMessageConverter());
        return messageHandler;
    }

    @Bean
    public MqttTransportAdapter mqttTransportAdapter(MqttModuleProperties properties,
                                                     ObjectProvider<Mqttv5PahoMessageDrivenChannelAdapter> inboundAdapterProvider,
                                                     ObjectProvider<Mqttv5PahoMessageHandler> outboundHandlerProvider,
                                                     MqttExceptionTranslator exceptionTranslator) {
        return new PahoV5MqttTransportClient(properties,
                inboundAdapterProvider.getIfAvailable(),
                outboundHandlerProvider.getIfAvailable(),
                exceptionTranslator);
    }
}
