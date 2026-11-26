package org.dw.mqtt.v3.config;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import org.dw.mqtt.common.support.MqttClientIdResolver;
import org.dw.mqtt.common.support.MqttQosValidator;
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
        validateConnection();
        validateInbound();
        validateOutbound();
        validateClientIds();
        validateSubscriptions();
        validateAllowedPatterns();
    }

    private void validateConnection() {
        String[] uris = properties.getConnection().getUris();
        if (uris.length == 0 || Arrays.stream(uris).anyMatch(uri -> uri == null || uri.isBlank())) {
            throw new MqttConfigurationException("spring.mqtt.v3.connection.uris 不能为空");
        }
        if (properties.getConnection().getActionTimeoutMillis() <= 0) {
            throw new MqttConfigurationException("spring.mqtt.v3.connection.action-timeout-millis 必须大于 0");
        }
    }

    private void validateInbound() {
        if (properties.getInbound().isEnabled()) {
            boolean persistent = MqttClientIdResolver
                .isPersistentV3Session(properties.getConnection().isCleanSession());
            String resolved = MqttClientIdResolver.resolve(properties.getInbound().getClientId(), "v3", "in",
                    persistent, "spring.mqtt.v3.inbound.client-id");
            properties.getInbound().setClientId(resolved);
            if (properties.getInbound().getSubscriptions().isEmpty()) {
                throw new MqttConfigurationException("启用 MQTT V3 入站时 spring.mqtt.v3.inbound.subscriptions 不能为空");
            }
        }
    }

    private void validateOutbound() {
        if (properties.getOutbound().isEnabled()) {
            boolean persistent = MqttClientIdResolver
                .isPersistentV3Session(properties.getConnection().isCleanSession());
            String resolved = MqttClientIdResolver.resolve(properties.getOutbound().getClientId(), "v3", "out",
                    persistent, "spring.mqtt.v3.outbound.client-id");
            properties.getOutbound().setClientId(resolved);
            if (!MqttQosValidator.isValid(properties.getOutbound().getDefaultQos())) {
                throw new MqttConfigurationException("spring.mqtt.v3.outbound.default-qos 必须在 0 到 2 之间");
            }
        }
    }

    private void validateClientIds() {
        if (properties.getInbound().isEnabled() && properties.getOutbound().isEnabled()
                && properties.getInbound().getClientId() != null
                && properties.getInbound().getClientId().equals(properties.getOutbound().getClientId())) {
            throw new MqttConfigurationException("MQTT V3 入站和出站客户端不能使用同一个 client-id", null,
                    Map.of("clientId", properties.getInbound().getClientId()));
        }
    }

    private void validateSubscriptions() {
        boolean invalidSubscription = properties.getInbound()
            .getSubscriptions()
            .stream()
            .anyMatch(subscription -> !isValidSubscription(subscription));
        if (invalidSubscription) {
            throw new MqttConfigurationException("spring.mqtt.v3.inbound.subscriptions 存在非法配置", null,
                    Map.of("subscriptions", Arrays.toString(properties.getInbound().getSubscriptions().toArray())));
        }
    }

    private boolean isValidSubscription(MqttV3Properties.Subscription subscription) {
        return subscription != null && MqttTopicPatternMatcher.isValidPattern(subscription.getTopic())
                && MqttQosValidator.isValid(subscription.getQos());
    }

    private void validateAllowedPatterns() {
        properties.getInbound().getAllowedTopicPatterns().forEach(pattern -> {
            if (!MqttTopicPatternMatcher.isValidPattern(pattern)) {
                throw new MqttConfigurationException("spring.mqtt.v3.inbound.allowed-topic-patterns 存在非法主题模式", null,
                        Map.of("pattern", Objects.toString(pattern, "")));
            }
        });
    }

}
