package org.dw.mqtt.spring.integration.mqtt.v5.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.integration.dsl.MessageChannels;
import org.springframework.integration.mqtt.core.Mqttv5ClientManager;
import org.springframework.integration.mqtt.outbound.Mqttv5PahoMessageHandler;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.converter.StringMessageConverter;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.config.MQTTProperties;

@Slf4j
@Configuration
@ConditionalOnBean(MqttV5Configuration.class)
@EnableConfigurationProperties(MQTTProperties.class)
@ComponentScan(basePackages = "org.dw.mqtt")
public class OutboundConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "outputChannel")
    public MessageChannel outputChannel() {
        return MessageChannels.direct().getObject();
    }

    @Bean
    public MessageHandler mqttOutbound(Mqttv5ClientManager mqttv5outboundClientManager, MQTTProperties mqttProperties) {
        Mqttv5PahoMessageHandler messageHandler = new Mqttv5PahoMessageHandler(mqttv5outboundClientManager);
        // 发送消息内带有mqqtt_topic属性的以这个为准，没有以默认主题为准
        messageHandler.setDefaultTopic(mqttProperties.getDefaultTopic());
        // 设置异步发送
        messageHandler.setAsync(true);
        messageHandler.setConverter(new StringMessageConverter());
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