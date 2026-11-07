package org.dw.mqtt.common.support;

import java.nio.charset.StandardCharsets;

/**
 * MQTT 主题匹配工具。
 * <p>
 * 按 MQTT topic token 逐级匹配，避免把 `+` / `#` 简单替换为正则后误伤特殊字符或 错误处理 `#` 的零级匹配语义。
 */
public final class MqttTopicPatternMatcher {

    private MqttTopicPatternMatcher() {
    }

    /**
     * 使用 MQTT 通配符规则匹配主题。
     */
    public static boolean matches(String topic, String pattern) {
        if (!isValidTopic(topic) || !isValidPattern(pattern)) {
            return false;
        }
        if (topic.startsWith("$") && (pattern.startsWith("+") || pattern.startsWith("#"))) {
            return false;
        }
        return matchesTokens(topic.split("/", -1), pattern.split("/", -1));
    }

    private static boolean matchesTokens(String[] topicTokens, String[] patternTokens) {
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
        if (!isValidText(pattern)) {
            return false;
        }
        String[] tokens = pattern.split("/", -1);
        for (int index = 0; index < tokens.length; index++) {
            String token = tokens[index];
            if (!isValidToken(token, index == tokens.length - 1)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isValidTopic(String topic) {
        return isValidText(topic) && !topic.contains("#") && !topic.contains("+");
    }

    private static boolean isValidText(String value) {
        return value != null && !value.isEmpty() && value.indexOf('\u0000') < 0
                && value.getBytes(StandardCharsets.UTF_8).length <= 65535;
    }

    private static boolean isValidToken(String token, boolean last) {
        if (token.contains("#")) {
            return "#".equals(token) && last;
        }
        return !token.contains("+") || "+".equals(token);
    }

}
