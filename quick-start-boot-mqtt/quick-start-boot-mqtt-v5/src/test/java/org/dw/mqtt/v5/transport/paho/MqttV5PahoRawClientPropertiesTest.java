package org.dw.mqtt.v5.transport.paho;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.dw.mqtt.v5.model.MqttV5Properties;
import org.dw.mqtt.v5.model.MqttV5UserProperty;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;
import org.eclipse.paho.mqttv5.common.packet.UserProperty;
import org.junit.jupiter.api.Test;

class MqttV5PahoRawClientPropertiesTest {

    private final MqttV5PahoRawClient client = new MqttV5PahoRawClient(null, null, null, null, null, null, null);

    @Test
    void shouldMapStronglyTypedPropertiesToPahoProperties() throws Exception {
        MqttV5Properties source = new MqttV5Properties(
                List.of(new MqttV5UserProperty("traceId", "t-1")),
                "reply/topic",
                "c-1".getBytes(StandardCharsets.UTF_8),
                "application/json",
                1,
                30L);

        MqttProperties mapped = toPahoProperties(source);

        assertThat(mapped.getUserProperties()).extracting(UserProperty::getKey, UserProperty::getValue)
                .containsExactly(tuple("traceId", "t-1"));
        assertThat(mapped.getResponseTopic()).isEqualTo("reply/topic");
        assertThat(mapped.getCorrelationData()).containsExactly("c-1".getBytes(StandardCharsets.UTF_8));
        assertThat(mapped.getContentType()).isEqualTo("application/json");
        assertThat(mapped.getPayloadFormat()).isTrue();
        assertThat(mapped.getMessageExpiryInterval()).isEqualTo(30L);
    }

    @Test
    void shouldRestoreStronglyTypedPropertiesFromPahoProperties() throws Exception {
        MqttProperties source = new MqttProperties();
        source.setUserProperties(List.of(new UserProperty("traceId", "t-1")));
        source.setResponseTopic("reply/topic");
        source.setCorrelationData("c-1".getBytes(StandardCharsets.UTF_8));
        source.setContentType("application/json");
        source.setPayloadFormat(true);
        source.setMessageExpiryInterval(30L);

        MqttV5Properties restored = fromPahoProperties(source);

        assertThat(restored.userProperties()).containsExactly(new MqttV5UserProperty("traceId", "t-1"));
        assertThat(restored.responseTopic()).isEqualTo("reply/topic");
        assertThat(restored.correlationData()).containsExactly("c-1".getBytes(StandardCharsets.UTF_8));
        assertThat(restored.contentType()).isEqualTo("application/json");
        assertThat(restored.payloadFormatIndicator()).isEqualTo(1);
        assertThat(restored.messageExpiryIntervalSeconds()).isEqualTo(30L);
    }

    @Test
    void shouldRestorePahoDefaultPayloadFormatIndicatorAsZero() throws Exception {
        MqttV5Properties restored = fromPahoProperties(new MqttProperties());

        assertThat(restored.payloadFormatIndicator()).isZero();
    }

    @Test
    void shouldRejectInvalidPayloadFormatIndicator() throws Exception {
        MqttV5Properties source = new MqttV5Properties(List.of(), null, null, null, 2, null);

        assertThatThrownBy(() -> toPahoProperties(source))
                .isInstanceOf(InvocationTargetException.class)
                .hasCauseInstanceOf(org.dw.mqtt.common.exception.MqttConfigurationException.class);
    }

    private MqttProperties toPahoProperties(MqttV5Properties properties) throws Exception {
        Method method = MqttV5PahoRawClient.class.getDeclaredMethod("toPahoProperties", MqttV5Properties.class);
        method.setAccessible(true);
        return (MqttProperties) method.invoke(client, properties);
    }

    private MqttV5Properties fromPahoProperties(MqttProperties properties) throws Exception {
        Method method = MqttV5PahoRawClient.class.getDeclaredMethod("fromPahoProperties", MqttProperties.class);
        method.setAccessible(true);
        return (MqttV5Properties) method.invoke(client, properties);
    }
}
