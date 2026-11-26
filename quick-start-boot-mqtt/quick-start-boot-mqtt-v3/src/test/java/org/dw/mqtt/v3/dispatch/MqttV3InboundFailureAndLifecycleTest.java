package org.dw.mqtt.v3.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.common.exception.MqttConnectionException;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.dw.mqtt.v3.api.MqttV3RawClient;
import org.dw.mqtt.v3.config.MqttV3Properties;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;
import org.dw.mqtt.v3.model.MqttV3Subscription;
import org.junit.jupiter.api.Test;

class MqttV3InboundFailureAndLifecycleTest {

    @Test
    void shouldPublishFailuresWithOriginalEnvelopeAndContext() {
        List<Object> events = new ArrayList<>();
        var handler = new MqttV3DefaultInboundFailureHandler(events::add);
        var envelope = new MqttV3InboundEnvelope("in", "a/b", new byte[0], 1, false, 2, null);
        var cause = new IllegalStateException("business");
        handler.handle(envelope, cause);
        var event = (MqttV3InboundFailureEvent) events.get(0);
        assertThat(event.getEnvelope()).isSameAs(envelope);
        assertThat(event.getFailure().getCategory()).isEqualTo(MqttExceptionCategory.SYSTEM);
        assertThat(event.getFailure()).hasCause(cause);
        assertThat(event.getFailure().getContext()).containsEntry("topic", "a/b").containsEntry("clientId", "in");
        handler.handle(null, new IllegalStateException("no envelope"));
        assertThat(((MqttV3InboundFailureEvent) events.get(1)).getFailure().getContext()).isEmpty();
    }

    @Test
    void shouldPublishAllMqttFailuresWithoutRethrowing() {
        List<Object> events = new ArrayList<>();
        var handler = new MqttV3DefaultInboundFailureHandler(events::add);
        var error = new MqttException("BUSINESS", MqttExceptionCategory.BUSINESS, true, "retry", null, Map.of());
        handler.handle(null, error);
        assertThat(((MqttV3InboundFailureEvent) events.get(0)).getFailure()).isSameAs(error);
        new MqttV3DefaultInboundFailureHandler(null).handle(null, error);
        var configuration = new MqttConfigurationException("configuration");
        handler.handle(null, configuration);
        var connection = new MqttConnectionException("connection", null, Map.of());
        handler.handle(null, connection);
        assertThat(events).hasSize(3);
        assertThat(((MqttV3InboundFailureEvent) events.get(1)).getFailure()).isSameAs(configuration);
        assertThat(((MqttV3InboundFailureEvent) events.get(2)).getFailure()).isSameAs(connection);
    }

    @Test
    void shouldSubscribeAndStopOnlyOnce() {
        MqttV3RawClient raw = mock(MqttV3RawClient.class);
        MqttV3Properties properties = new MqttV3Properties();
        var subscription = new MqttV3Properties.Subscription();
        subscription.setTopic("a/+");
        properties.getInbound().getSubscriptions().add(subscription);
        var lifecycle = new MqttV3TransportLifecycle(raw, properties);
        assertThat(lifecycle.isRunning()).isFalse();
        lifecycle.start();
        lifecycle.start();
        assertThat(lifecycle.isRunning()).isTrue();
        verify(raw).subscribe(List.of(new MqttV3Subscription("a/+", 1)));
        lifecycle.stop();
        lifecycle.stop();
        verify(raw, times(1)).disconnect();
        assertThat(lifecycle.isRunning()).isFalse();
        properties.getInbound().setEnabled(false);
        lifecycle.start();
        verify(raw, times(1)).subscribe(List.of(new MqttV3Subscription("a/+", 1)));
    }

}
