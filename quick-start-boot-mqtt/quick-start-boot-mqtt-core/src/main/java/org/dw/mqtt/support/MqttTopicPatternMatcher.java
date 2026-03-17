package org.dw.mqtt.support;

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
        // 这里把 MQTT 的 `+` / `#` 规则映射成正则表达式，供白名单校验和测试场景复用。
        String regex = pattern
                .replace(".", "\\.")
                .replace("$", "\\$")
                .replace("+", "[^/]+")
                .replace("#", ".+");
        return topic.matches("^" + regex + "$");
    }
}
