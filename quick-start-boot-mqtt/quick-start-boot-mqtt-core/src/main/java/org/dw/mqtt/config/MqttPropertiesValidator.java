package org.dw.mqtt.config;

import java.util.Arrays;
import java.util.Map;

import org.dw.mqtt.exception.MqttConfigurationException;
import org.springframework.beans.factory.InitializingBean;

/**
 * MQTT 配置启动期校验器。
 * <p>
 * 这里采用 fail-fast 策略：只要存在“运行后一定会出错”的配置组合，就在容器启动阶段直接失败，
 * 避免把问题拖到第一次 connect、subscribe 或 publish 时才暴露。
 */
public class MqttPropertiesValidator implements InitializingBean {

    private final MqttModuleProperties properties;

    public MqttPropertiesValidator(MqttModuleProperties properties) {
        this.properties = properties;
    }

    @Override
    public void afterPropertiesSet() {
        if (properties.getConnection().getUris().length == 0) {
            throw new MqttConfigurationException("spring.mqtt.connection.uris 不能为空");
        }
        String protocolVersion = properties.getConnection().getProtocolVersion();
        if (!"v3".equalsIgnoreCase(protocolVersion) && !"v5".equalsIgnoreCase(protocolVersion)) {
            throw new MqttConfigurationException("spring.mqtt.connection.protocol-version 仅支持 v3 或 v5",
                    null,
                    Map.of("protocolVersion", protocolVersion));
        }
        if (properties.getInbound().isEnabled()) {
            if (properties.getInbound().getClientId() == null || properties.getInbound().getClientId().isBlank()) {
                throw new MqttConfigurationException("启用入站时 spring.mqtt.inbound.client-id 不能为空");
            }
            if (properties.getInbound().getSubscriptions().isEmpty()) {
                throw new MqttConfigurationException("启用入站时 spring.mqtt.inbound.subscriptions 不能为空");
            }
        }
        if (properties.getOutbound().isEnabled()
                && (properties.getOutbound().getClientId() == null || properties.getOutbound().getClientId().isBlank())) {
            throw new MqttConfigurationException("启用出站时 spring.mqtt.outbound.client-id 不能为空");
        }
        if (properties.getInbound().isEnabled()
                && properties.getOutbound().isEnabled()
                && properties.getInbound().getClientId() != null
                && properties.getInbound().getClientId().equals(properties.getOutbound().getClientId())) {
            // 入站和出站共用 client-id 会导致底层 broker 把旧连接踢下线，
            // 因而这里直接在启动期阻断。
            throw new MqttConfigurationException("入站和出站客户端不能使用同一个 client-id",
                    null,
                    Map.of("clientId", properties.getInbound().getClientId()));
        }
        boolean invalidSubscription = properties.getInbound().getSubscriptions().stream()
                .anyMatch(subscription -> subscription.getTopic() == null || subscription.getTopic().isBlank()
                        || subscription.getQos() < 0 || subscription.getQos() > 2);
        if (invalidSubscription) {
            throw new MqttConfigurationException("spring.mqtt.inbound.subscriptions 存在非法配置",
                    null,
                    Map.of("subscriptions", Arrays.toString(properties.getInbound().getSubscriptions().toArray())));
        }
    }
}
