package org.dw.mqtt.spring.integration.v3.config;

import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.annotation.IntegrationComponentScan;
import org.springframework.integration.config.EnableIntegration;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.integration.dsl.MessageChannels;
import org.springframework.integration.mqtt.core.Mqttv3ClientManager;
import org.springframework.messaging.MessageChannel;
import org.springframework.util.StringUtils;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.config.MQTTProperties;

@Slf4j
@Configuration
@EnableConfigurationProperties(MQTTProperties.class)
// 启用Spring Integration支持
@EnableIntegration
// // 允许扫描@MessagingGateway注解的接口
@IntegrationComponentScan({"org.dw.mqtt"})
@ComponentScan(basePackages = "org.dw.mqtt")
public class MqttV3Configuration {

    @Bean
    public MqttConnectOptions mqttConnectOptions(MQTTProperties mqttProperties) {
        MqttConnectOptions options = new MqttConnectOptions();
        options.setServerURIs(mqttProperties.getUris());
        options.setCleanSession(false);
        // 启用 Paho 自动重连
        options.setAutomaticReconnect(true);
        // 如果需要用户名密码认证
        if (StringUtils.hasText(mqttProperties.getUsername()) && StringUtils.hasText(mqttProperties.getPassword())) {
            options.setUserName(mqttProperties.getUsername());
            options.setPassword(mqttProperties.getPassword().toCharArray());
        }
        return options;
    }

    @Bean
    public Mqttv3ClientManager mqttv3inboundClientManager(MqttConnectOptions mqttConnectOptions,MQTTProperties mqttProperties) {
        return new Mqttv3ClientManager(mqttConnectOptions, mqttProperties.getConsumerClientId());
    }

    @Bean
    public Mqttv3ClientManager mqttv3outboundClientManager(MqttConnectOptions mqttConnectOptions,MQTTProperties mqttProperties) {
        return new Mqttv3ClientManager(mqttConnectOptions, mqttProperties.getProducerClientId());
    }

    /**
     * errorChannel 的名称是 Spring Integration 的默认约定，框架会自动将未捕获的异常路由到该通道。通常建议自定义一个同名称的bean
     * 如果未定义此 Bean，框架会隐式创建一个 DirectChannel 类型的 errorChannel，此时抛出异常不会主动发送到errorChannel
     * ，目前测试到需要将发送通道配置异步线程的形式，才会发送到errorChannel
     * 如果未定义此 Bean，框架会隐式创建一个 DirectChannel 类型的 errorChannel，
     * 但通常建议显式定义（例如使用 PublishSubscribeChannel 支持多个订阅者）
     *
     * @return
     * @author Wei Ding
     * @date 2025/6/10 17:48
     * @since 1.0.0
     */
    @Bean
    public MessageChannel errorChannel() {
        return MessageChannels.publishSubscribe().getObject();
    }

    // 错误处理,可以添加多个errorHandlingFlow，处理来自不同错误channel的处理器，比如通用错误channel和特定业务错误channel
    @Bean
    @ConditionalOnMissingBean(name = "errorHandlingFlow")
    public IntegrationFlow errorHandlingFlow(MessageChannel errorChannel) {
        return IntegrationFlow.from(errorChannel)
                .handle(message -> {
                    log.debug("Error occurred in integration flow:");
                    log.debug("Headers: {}, Payload: {}", message.getHeaders(), message.getPayload());
                })
                .get();
    }
}