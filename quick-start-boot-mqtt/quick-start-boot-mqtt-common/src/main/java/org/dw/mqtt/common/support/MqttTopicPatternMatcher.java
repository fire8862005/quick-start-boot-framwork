package org.dw.mqtt.common.support;

/**
 * MQTT 主题匹配工具。
 * <p>
 * 按 MQTT topic token 逐级匹配，避免把 `+` / `#` 简单替换为正则后误伤特殊字符或
 * 错误处理 `#` 的零级匹配语义。
 */
public final class MqttTopicPatternMatcher {

    private MqttTopicPatternMatcher() {
    }

    /**
     * 使用 MQTT 通配符规则匹配主题。
     */
    public static boolean matches(String topic, String pattern) {
        if (topic == null || topic.isBlank() || pattern == null || pattern.isBlank() || !isValidPattern(pattern)) {
            return false;
        }
        String[] topicTokens = topic.split("/", -1);
        String[] patternTokens = pattern.split("/", -1);
        int topicIndex = 0;
        for (int patternIndex = 0; patternIndex < patternTokens.length; patternIndex++) {
            String patternToken = patternTokens[patternIndex];
            if ("#".equals(patternToken)) {
                return patternIndex == patternTokens.length - 1;
            }
            if (topicIndex >= topicTokens.length) {
                return false;
            }
            if (!"+".equals(patternToken) && !patternToken.equals(topicTokens[topicIndex])) {
                return false;
            }
            topicIndex++;
        }
        return topicIndex == topicTokens.length;
    }

    /**
     * 校验 pattern 是否满足本框架支持的 MQTT 通配符声明规则。
     */
    public static boolean isValidPattern(String pattern) {
        if (pattern == null || pattern.isBlank()) {
            return false;
        }
        String[] tokens = pattern.split("/", -1);
        for (int index = 0; index < tokens.length; index++) {
            String token = tokens[index];
            if (token.contains("#") && (!"#".equals(token) || index != tokens.length - 1)) {
                return false;
            }
            if (token.contains("+") && !"+".equals(token)) {
                return false;
            }
        }
        return true;
    }
}
