package org.dw.mqtt.common.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MqttTopicPatternMatcherTest {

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
