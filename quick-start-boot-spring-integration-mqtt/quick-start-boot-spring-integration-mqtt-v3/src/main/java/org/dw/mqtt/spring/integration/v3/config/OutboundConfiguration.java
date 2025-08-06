package org.dw.mqtt.spring.integration.v3.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.integration.dsl.MessageChannels;
import org.springframework.integration.mqtt.core.Mqttv3ClientManager;
import org.springframework.integration.mqtt.outbound.MqttPahoMessageHandler;
import org.springframework.integration.mqtt.support.DefaultPahoMessageConverter;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.config.MQTTProperties;

@Slf4j
@Configuration
@ConditionalOnBean(MqttV3Configuration.class)
@EnableConfigurationProperties(MQTTProperties.class)
@ComponentScan(basePackages = "org.dw.mqtt")
public class OutboundConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "outputChannel")
    public MessageChannel outputChannel() {
        return MessageChannels.direct().getObject();
    }

    @Bean
    public MessageHandler mqttOutbound(Mqttv3ClientManager mqttv3outboundClientManager, MQTTProperties mqttProperties) {
        MqttPahoMessageHandler messageHandler = new MqttPahoMessageHandler(mqttv3outboundClientManager);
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