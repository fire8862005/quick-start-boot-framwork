package org.dw.mqtt.v5.transport.paho;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;

import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.common.exception.MqttPublishOutcomeUnknownException;
import org.dw.mqtt.common.support.DefaultMqttExceptionTranslator;
import org.dw.mqtt.v5.config.MqttV5Properties;
import org.dw.mqtt.v5.model.MqttV5OutboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5Subscription;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.junit.jupiter.api.Test;

class MqttV5PahoRawClientConcurrencyTest {

    @Test
    void shouldConnectOutboundOnlyOnceForConcurrentPublish() throws Exception {
        AtomicBoolean connected = new AtomicBoolean();
        MqttAsyncClient outboundClient = mock(MqttAsyncClient.class);
        IMqttToken token = completedToken();
        when(outboundClient.isConnected()).thenAnswer(ignored -> connected.get());
        when(outboundClient.connect(any(MqttConnectionOptions.class))).thenAnswer(ignored -> {
            connected.set(true);
            return token;
        });
        when(outboundClient.publish(anyString(), any(MqttMessage.class))).thenReturn(token);
        when(token.getMessageId()).thenReturn(7);

        MqttV5PahoRawClient client = new MqttV5PahoRawClient(outboundOnlyProperties(), null, null, null, outboundClient,
                new MqttConnectionOptions(), new MqttConnectionOptions());

        runConcurrently(() -> {
            client.publish(new MqttV5OutboundEnvelope("devices/1/down", new byte[] { 1 }, 1, false,
                    org.dw.mqtt.v5.model.MqttV5Properties.empty()));
            return null;
        });

        verify(outboundClient, times(1)).connect(any(MqttConnectionOptions.class));
        verify(outboundClient, times(8)).publish(anyString(), any(MqttMessage.class));
    }

    @Test
    void shouldConnectInboundOnlyOnceForConcurrentSubscribe() throws Exception {
        AtomicBoolean connected = new AtomicBoolean();
        MqttAsyncClient inboundClient = mock(MqttAsyncClient.class);
        IMqttToken token = completedToken();
        when(inboundClient.isConnected()).thenAnswer(ignored -> connected.get());
        when(inboundClient.connect(any(MqttConnectionOptions.class))).thenAnswer(ignored -> {
            connected.set(true);
            return token;
        });
        when(inboundClient.subscribe(any(String[].class), any(int[].class))).thenReturn(token);

        MqttV5PahoRawClient client = new MqttV5PahoRawClient(inboundOnlyProperties(), null, null, inboundClient, null,
                new MqttConnectionOptions(), new MqttConnectionOptions());

        runConcurrently(() -> {
            client.subscribe(List.of(new MqttV5Subscription("devices/+/up", 1)));
            return null;
        });

        verify(inboundClient, times(1)).connect(any(MqttConnectionOptions.class));
        verify(inboundClient, times(8)).subscribe(any(String[].class), any(int[].class));
    }

    @Test
    void shouldReportDisconnectedAfterDisconnect() throws Exception {
        AtomicBoolean connected = new AtomicBoolean(true);
        MqttAsyncClient outboundClient = mock(MqttAsyncClient.class);
        IMqttToken token = completedToken();
        when(outboundClient.isConnected()).thenAnswer(ignored -> connected.get());
        when(outboundClient.disconnect()).thenAnswer(ignored -> {
            connected.set(false);
            return token;
        });

        MqttV5PahoRawClient client = new MqttV5PahoRawClient(outboundOnlyProperties(), null, null, null, outboundClient,
                new MqttConnectionOptions(), new MqttConnectionOptions());
        client.disconnect();

        assertThat(client.isConnected()).isFalse();
    }

    @Test
    void shouldPublishUsingOutboundDefaultTopicQosAndRetained() throws Exception {
        MqttAsyncClient outboundClient = mock(MqttAsyncClient.class);
        IMqttToken publishToken = completedToken();
        when(outboundClient.isConnected()).thenReturn(true);
        when(outboundClient.publish(anyString(), any(MqttMessage.class))).thenReturn(publishToken);
        when(publishToken.getMessageId()).thenReturn(11);

        MqttV5Properties properties = outboundOnlyProperties();
        properties.getOutbound().setDefaultTopic("device/default");
        properties.getOutbound().setDefaultQos(2);
        properties.getOutbound().setRetained(true);

        MqttV5PahoRawClient client = new MqttV5PahoRawClient(properties, null, null, null, outboundClient,
                new MqttConnectionOptions(), new MqttConnectionOptions());
        var result = client.publish(new byte[] { 9 });
        assertThat(result.topic()).isEqualTo("device/default");
        assertThat(result.qos()).isEqualTo(2);
        assertThat(result.retained()).isTrue();

        properties.getOutbound().setDefaultTopic(" ");
        assertThatThrownBy(() -> client.publish(new byte[] { 9 })).isInstanceOf(MqttConfigurationException.class);
    }

    @Test
    void shouldReportUnknownOutcomeWhenPublishWaitTimesOut() throws Exception {
        MqttAsyncClient outboundClient = mock(MqttAsyncClient.class);
        IMqttToken publishToken = mock(IMqttToken.class);
        when(outboundClient.isConnected()).thenReturn(true);
        when(outboundClient.publish(anyString(), any(MqttMessage.class))).thenReturn(publishToken);
        doThrow(new org.eclipse.paho.mqttv5.common.MqttException(
                org.eclipse.paho.mqttv5.client.MqttClientException.REASON_CODE_CLIENT_TIMEOUT))
            .when(publishToken)
            .waitForCompletion(1234L);
        MqttV5Properties properties = outboundOnlyProperties();
        properties.getConnection().setActionTimeoutMillis(1234L);
        MqttV5PahoRawClient client = new MqttV5PahoRawClient(properties, null, new DefaultMqttExceptionTranslator(),
                null, outboundClient, new MqttConnectionOptions(), new MqttConnectionOptions());

        assertThatThrownBy(() -> client.publish(new MqttV5OutboundEnvelope("devices/1/down", new byte[] { 1 }, 1, false,
                org.dw.mqtt.v5.model.MqttV5Properties.empty())))
            .isInstanceOfSatisfying(MqttPublishOutcomeUnknownException.class, exception -> {
                assertThat(exception.getErrorCode()).isEqualTo("MQTT_PUBLISH_OUTCOME_UNKNOWN");
                assertThat(exception.isRetryable()).isFalse();
                assertThat(exception.getContext()).containsEntry("deliveryOutcome", "UNKNOWN");
            });
        verify(outboundClient, times(1)).publish(anyString(), any(MqttMessage.class));
    }

    private static void runConcurrently(Callable<Void> task) throws Exception {
        var executor = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Void>> tasks = IntStream.range(0, 8).mapToObj(ignored -> task).toList();
            for (var future : executor.invokeAll(tasks)) {
                future.get();
            }
        }
        finally {
            executor.shutdownNow();
        }
    }

    private static IMqttToken completedToken() throws Exception {
        IMqttToken token = mock(IMqttToken.class);
        when(token.isComplete()).thenReturn(true);
        return token;
    }

    private static MqttV5Properties outboundOnlyProperties() {
        MqttV5Properties properties = baseProperties();
        properties.getInbound().setEnabled(false);
        properties.getOutbound().setEnabled(true);
        return properties;
    }

    private static MqttV5Properties inboundOnlyProperties() {
        MqttV5Properties properties = baseProperties();
        properties.getInbound().setEnabled(true);
        properties.getOutbound().setEnabled(false);
        return properties;
    }

    private static MqttV5Properties baseProperties() {
        MqttV5Properties properties = new MqttV5Properties();
        properties.getConnection().setUris(new String[] { "tcp://localhost:1883" });
        properties.getInbound().setClientId("v5-in");
        properties.getOutbound().setClientId("v5-out");
        return properties;
    }

}
