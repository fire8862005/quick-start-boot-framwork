package org.dw.mqtt.spring.integration.config;

import java.util.Arrays;
import java.util.Map;

import org.dw.mqtt.spring.integration.exception.MqttConfigurationException;
import org.springframework.beans.factory.InitializingBean;

/**
 * MQTT 配置启动期校验器。
 */
public class MqttPropertiesValidator implements InitializingBean {

    private final SpringIntegrationMqttProperties properties;

    public MqttPropertiesValidator(SpringIntegrationMqttProperties properties) {
        this.properties = properties;
    }

    @Override
    public void afterPropertiesSet() {
        if (properties.getConnection().getUris().length == 0) {
            throw new MqttConfigurationException("spring.integration.mqtt.connection.uris 不能为空");
        }
        String protocolVersion = properties.getConnection().getProtocolVersion();
        if (!"v3".equalsIgnoreCase(protocolVersion) && !"v5".equalsIgnoreCase(protocolVersion)) {
            throw new MqttConfigurationException("spring.integration.mqtt.connection.protocol-version 仅支持 v3 或 v5",
                    null,
                    Map.of("protocolVersion", protocolVersion));
        }
        if (properties.getInbound().isEnabled()) {
            if (properties.getInbound().getClientId() == null || properties.getInbound().getClientId().isBlank()) {
                throw new MqttConfigurationException("启用入站时 spring.integration.mqtt.inbound.client-id 不能为空");
            }
            if (properties.getInbound().getSubscriptions().isEmpty()) {
                throw new MqttConfigurationException("启用入站时 spring.integration.mqtt.inbound.subscriptions 不能为空");
            }
        }
        if (properties.getOutbound().isEnabled()
                && (properties.getOutbound().getClientId() == null || properties.getOutbound().getClientId().isBlank())) {
            throw new MqttConfigurationException("启用出站时 spring.integration.mqtt.outbound.client-id 不能为空");
        }
        if (properties.getInbound().isEnabled()
                && properties.getOutbound().isEnabled()
                && properties.getInbound().getClientId() != null
                && properties.getInbound().getClientId().equals(properties.getOutbound().getClientId())) {
            throw new MqttConfigurationException("入站和出站客户端不能使用同一个 client-id",
                    null,
                    Map.of("clientId", properties.getInbound().getClientId()));
        }
        boolean invalidSubscription = properties.getInbound().getSubscriptions().stream()
                .anyMatch(subscription -> subscription.getTopic() == null || subscription.getTopic().isBlank()
                        || subscription.getQos() < 0 || subscription.getQos() > 2);
        if (invalidSubscription) {
            throw new MqttConfigurationException("spring.integration.mqtt.inbound.subscriptions 存在非法配置",
                    null,
                    Map.of("subscriptions", Arrays.toString(properties.getInbound().getSubscriptions().toArray())));
        }
    }
}
