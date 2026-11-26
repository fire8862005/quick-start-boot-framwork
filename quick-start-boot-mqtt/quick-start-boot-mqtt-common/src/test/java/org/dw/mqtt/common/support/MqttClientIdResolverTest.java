package org.dw.mqtt.common.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.junit.jupiter.api.Test;

class MqttClientIdResolverTest {

    @Test
    void shouldTrimExplicitClientIdEvenInPersistentSession() {
        String resolved = MqttClientIdResolver.resolve("  stable-in  ", "v5", "in", true,
                "spring.mqtt.v5.inbound.client-id");
        assertThat(resolved).isEqualTo("stable-in");
    }

    @Test
    void shouldGenerateUniqueShortClientIdForStatelessSession() {
        String first = MqttClientIdResolver.resolve(null, "v5", "in", false, "spring.mqtt.v5.inbound.client-id");
        String second = MqttClientIdResolver.resolve(" ", "v5", "in", false, "spring.mqtt.v5.inbound.client-id");
        assertThat(first).startsWith("v5-in-").hasSizeLessThanOrEqualTo(23);
        assertThat(second).startsWith("v5-in-").isNotEqualTo(first);
    }

    @Test
    void shouldRejectBlankClientIdForPersistentSession() {
        assertThatThrownBy(
                () -> MqttClientIdResolver.resolve(" ", "v3", "in", true, "spring.mqtt.v3.inbound.client-id"))
            .isInstanceOf(MqttConfigurationException.class)
            .hasMessageContaining("spring.mqtt.v3.inbound.client-id");
    }

    @Test
    void shouldDetectPersistentSessionForV3AndV5() {
        assertThat(MqttClientIdResolver.isPersistentV3Session(true)).isFalse();
        assertThat(MqttClientIdResolver.isPersistentV3Session(false)).isTrue();
        assertThat(MqttClientIdResolver.isPersistentV5Session(true, null)).isFalse();
        assertThat(MqttClientIdResolver.isPersistentV5Session(true, 0L)).isFalse();
        assertThat(MqttClientIdResolver.isPersistentV5Session(false, 0L)).isTrue();
        assertThat(MqttClientIdResolver.isPersistentV5Session(true, 60L)).isTrue();
    }

}
