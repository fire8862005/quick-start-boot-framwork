package org.dw.mqtt.spring.integration.support;

/**
 * MQTT 主题匹配工具。
 */
public final class MqttTopicPatternMatcher {

    private MqttTopicPatternMatcher() {
    }

    /**
     * 使用 MQTT 通配符规则匹配主题。
     */
    public static boolean matches(String topic, String pattern) {
        if (topic == null || pattern == null || pattern.isBlank()) {
            return false;
        }
        String regex = pattern
                .replace(".", "\\.")
                .replace("$", "\\$")
                .replace("+", "[^/]+")
                .replace("#", ".+");
        return topic.matches("^" + regex + "$");
    }
}
