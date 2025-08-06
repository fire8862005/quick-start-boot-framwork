package org.dw.mqtt.spring.integration.v3.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.integration.dsl.MessageChannels;
import org.springframework.integration.endpoint.MessageProducerSupport;
import org.springframework.integration.json.JsonToObjectTransformer;
import org.springframework.integration.mqtt.core.Mqttv3ClientManager;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;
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
public class InboundConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "inputChannel")
    public MessageChannel inputChannel() {
        return MessageChannels.direct().getObject();
    }

    @Bean
    public MessageProducerSupport inbound(Mqttv3ClientManager mqttv3inboundClientManager, MQTTProperties mqttProperties) {
        MqttPahoMessageDrivenChannelAdapter adapter =
                new MqttPahoMessageDrivenChannelAdapter(mqttv3inboundClientManager
                        , mqttProperties.getConsumeTopics().toArray(new String[0]));

        // 使用默认的消息转换器（支持 payload 转换为 String/byte[]）
        DefaultPahoMessageConverter converter = new DefaultPahoMessageConverter();
        // 接收字节数组
        // converter.setPayloadAsBytes(true);
        adapter.setConverter(converter);
        // 不需要单独指定错误处理通道，除非需要特别处理
        // adapter.setErrorChannel(errorChannel);
        adapter.setQos(1);
        adapter.setCompletionTimeout(5000);
        return adapter;
    }

    @Bean
    public MessageHandler myMessageHandler() {
        return message -> {
            try {
                log.debug("Received data: {}", message);
            } catch (Exception e) {
                throw new RuntimeException("Error processing message", e);
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqttInboundFlow")
    public IntegrationFlow mqttInboundFlow(MessageProducerSupport inbound, MessageChannel inputChannel
            , MessageHandler myMessageHandler) {
        return IntegrationFlow.from(inbound)
                .channel(inputChannel)
                .transform(new JsonToObjectTransformer())
                .handle(myMessageHandler)
                .get();
    }
}