package org.dw.mqtt.v3.config;

import java.util.Arrays;
import java.util.Map;
import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.common.support.MqttTopicPatternMatcher;
import org.springframework.beans.factory.InitializingBean;

/**
 * MQTT V3 配置启动期校验器。
 */
public class MqttV3PropertiesValidator implements InitializingBean {
    private final MqttV3Properties properties;

    public MqttV3PropertiesValidator(MqttV3Properties properties) {
        this.properties = properties;
    }

    @Override
    public void afterPropertiesSet() {
        if (properties.getConnection().getUris().length == 0) {
            throw new MqttConfigurationException("spring.mqtt.v3.connection.uris 不能为空");
        }
        if (properties.getInbound().isEnabled()) {
            if (properties.getInbound().getClientId() == null || properties.getInbound().getClientId().isBlank()) {
                throw new MqttConfigurationException("启用 MQTT V3 入站时 spring.mqtt.v3.inbound.client-id 不能为空");
            }
            if (properties.getInbound().getSubscriptions().isEmpty()) {
                throw new MqttConfigurationException("启用 MQTT V3 入站时 spring.mqtt.v3.inbound.subscriptions 不能为空");
            }
        }
        if (properties.getOutbound().isEnabled() && (properties.getOutbound().getClientId() == null || properties.getOutbound().getClientId().isBlank())) {
            throw new MqttConfigurationException("启用 MQTT V3 出站时 spring.mqtt.v3.outbound.client-id 不能为空");
        }
        if (properties.getInbound().isEnabled() && properties.getOutbound().isEnabled()
                && properties.getInbound().getClientId() != null
                && properties.getInbound().getClientId().equals(properties.getOutbound().getClientId())) {
            throw new MqttConfigurationException("MQTT V3 入站和出站客户端不能使用同一个 client-id",
                    null,
                    Map.of("clientId", properties.getInbound().getClientId()));
        }
        boolean invalidSubscription = properties.getInbound().getSubscriptions().stream()
                .anyMatch(subscription -> subscription.getTopic() == null || subscription.getTopic().isBlank()
                        || subscription.getQos() < 0 || subscription.getQos() > 2);
        if (invalidSubscription) {
            throw new MqttConfigurationException("spring.mqtt.v3.inbound.subscriptions 存在非法配置",
                    null,
                    Map.of("subscriptions", Arrays.toString(properties.getInbound().getSubscriptions().toArray())));
        }
        properties.getInbound().getAllowedTopicPatterns().forEach(pattern -> {
            if (!MqttTopicPatternMatcher.isValidPattern(pattern)) {
                throw new MqttConfigurationException("spring.mqtt.v3.inbound.allowed-topic-patterns 存在非法主题模式",
                        null,
                        Map.of("pattern", pattern));
            }
        });
    }
}
