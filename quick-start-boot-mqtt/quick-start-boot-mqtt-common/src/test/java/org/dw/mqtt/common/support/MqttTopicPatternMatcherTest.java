package org.dw.mqtt.common.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class MqttTopicPatternMatcherTest {

    @ParameterizedTest
    @CsvSource({ "'$SYS/broker', '#', false", "'$SYS/broker', '+/broker', false", "'$SYS/broker', '$SYS/#', true",
            "'device/$status', 'device/+', true", "'device/', 'device/+', true", "'device', 'device/+', false",
            "'a/b', 'a', false", "'a', 'b', false", "'/', '+/+', true", "' ', ' ', true" })
    void shouldFollowMqttTopicRules(String topic, String pattern, boolean expected) {
        assertThat(MqttTopicPatternMatcher.matches(topic, pattern)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "a/#/b", "a+", "a#", "a/+b", "a\u0000b" })
    void shouldRejectInvalidPatterns(String pattern) {
        assertThat(MqttTopicPatternMatcher.isValidPattern(pattern)).isFalse();
        assertThat(MqttTopicPatternMatcher.matches("a/b", pattern)).isFalse();
    }

    @Test
    void shouldRejectInvalidTopicNamesAndOversizedFilters() {
        assertThat(MqttTopicPatternMatcher.matches(null, "#")).isFalse();
        assertThat(MqttTopicPatternMatcher.matches("a/+", "#")).isFalse();
        assertThat(MqttTopicPatternMatcher.matches("a/#", "#")).isFalse();
        assertThat(MqttTopicPatternMatcher.matches("a\u0000b", "#")).isFalse();
        assertThat(MqttTopicPatternMatcher.isValidPattern("测".repeat(21846))).isFalse();
        assertThat(MqttTopicPatternMatcher.isValidPattern("a".repeat(65535))).isTrue();
    }

    @Test
    void shouldMatchSingleLevelWildcard() {
        assertThat(MqttTopicPatternMatcher.matches("device/a/up", "device/+/up")).isTrue();
        assertThat(MqttTopicPatternMatcher.matches("device/a/b/up", "device/+/up")).isFalse();
    }

    @Test
    void shouldMatchMultiLevelWildcardIncludingZeroLevel() {
        assertThat(MqttTopicPatternMatcher.matches("device", "device/#")).isTrue();
        assertThat(MqttTopicPatternMatcher.matches("device/a/up", "device/#")).isTrue();
    }

    @Test
    void shouldRejectInvalidOrBlankPatterns() {
        assertThat(MqttTopicPatternMatcher.matches("device/a", "")).isFalse();
        assertThat(MqttTopicPatternMatcher.matches("device/a", "device/#/up")).isFalse();
        assertThat(MqttTopicPatternMatcher.matches("", "device/#")).isFalse();
    }

}
