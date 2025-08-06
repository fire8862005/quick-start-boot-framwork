package org.dw.mqtt.spring.integration.v3.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.integration.dsl.MessageChannels;
import org.springframework.integration.mqtt.core.MqttPahoClientFactory;
import org.springframework.integration.mqtt.outbound.MqttPahoMessageHandler;
import org.springframework.integration.mqtt.support.DefaultPahoMessageConverter;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.config.MQTTProperties;

@Slf4j
@AutoConfiguration
@EnableConfigurationProperties(MQTTProperties.class)
public class OutboundConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "outputChannel")
    public MessageChannel outputChannel() {
        return MessageChannels.direct().getObject();
    }

    @Bean
    public MessageHandler mqttOutbound(MqttPahoClientFactory mqttClientFactory, MQTTProperties mqttProperties) {
        MqttPahoMessageHandler messageHandler = new MqttPahoMessageHandler(mqttProperties.getProducerClientId(), mqttClientFactory);
        // 发送消息内带有mqqtt_topic属性的以这个为准，没有以默认主题为准
        messageHandler.setDefaultTopic(mqttProperties.getDefaultTopic());
        // 设置异步发送
        messageHandler.setAsync(true);
        messageHandler.setConverter(new DefaultPahoMessageConverter());
        return messageHandler;
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttOutboundFlow")
    public IntegrationFlow mqttOutboundFlow(MessageChannel outputChannel, MessageHandler mqttOutbound) {
        return IntegrationFlow.from(outputChannel)
                // 处理消息并发送到MQTT
                .handle(mqttOutbound)
                .get();
    }
}