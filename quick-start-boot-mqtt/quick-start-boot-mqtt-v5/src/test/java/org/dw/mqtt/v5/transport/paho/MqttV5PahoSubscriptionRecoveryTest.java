package org.dw.mqtt.v5.transport.paho;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.common.exception.MqttConnectionException;
import org.dw.mqtt.common.support.DefaultMqttExceptionTranslator;
import org.dw.mqtt.v5.config.MqttV5Properties;
import org.dw.mqtt.v5.dispatch.MqttV5InboundDispatchService;
import org.dw.mqtt.v5.model.MqttV5Subscription;
import org.eclipse.paho.mqttv5.client.MqttActionListener;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttCallback;

import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MqttV5PahoSubscriptionRecoveryTest {

    private final MqttAsyncClient inbound = mock(MqttAsyncClient.class);

    private final MqttAsyncClient outbound = mock(MqttAsyncClient.class);

    private final IMqttToken token = mock(IMqttToken.class);

    private final MqttV5InboundDispatchService dispatchService = mock(MqttV5InboundDispatchService.class);

    private MqttV5PahoRawClient client;

    private MqttCallback callback;

    @BeforeEach
    void prepare() throws Exception {
        MqttV5Properties properties = new MqttV5Properties();
        properties.getConnection().setActionTimeoutMillis(1234L);
        properties.getInbound().setClientId("in");
        properties.getOutbound().setClientId("out");
        when(inbound.isConnected()).thenReturn(true);
        when(outbound.isConnected()).thenReturn(true);
        when(inbound.getClientId()).thenReturn("in");
        when(outbound.getClientId()).thenReturn("out");
        when(inbound.subscribe(any(String[].class), any(int[].class))).thenReturn(token);
        when(inbound.unsubscribe(any(String.class))).thenReturn(token);
        when(inbound.connect(any(MqttConnectionOptions.class))).thenReturn(token);
        when(inbound.disconnect()).thenReturn(token);
        when(outbound.disconnect()).thenReturn(token);
        client = new MqttV5PahoRawClient(properties, dispatchService, new DefaultMqttExceptionTranslator(), inbound,
                outbound, new MqttConnectionOptions(), new MqttConnectionOptions());
        ArgumentCaptor<MqttCallback> callbacks = ArgumentCaptor.forClass(MqttCallback.class);
        verify(inbound).setCallback(callbacks.capture());
        callback = (MqttCallback) callbacks.getValue();
    }

    @Test
    void shouldRestoreLatestQosWithoutBlockingCallbackThread() throws Exception {
        client.subscribe(new MqttV5Subscription("device/+", 0));
        verify(token).waitForCompletion(1234L);
        client.subscribe(new MqttV5Subscription("device/+", 2));
        clearInvocations(inbound, token);
        callback.connectComplete(true, "tcp://localhost:1883");
        verify(inbound).subscribe(eq(new String[] { "device/+" }), eq(new int[] { 2 }), eq(null),
                any(MqttActionListener.class));
        verify(token, never()).waitForCompletion();
        verify(token, never()).waitForCompletion(anyLong());
    }

    @Test
    void shouldSwallowRuntimeExceptionInMessageArrivedCallback() {
        doThrow(new MqttConfigurationException("missing handler")).when(dispatchService).dispatch(any());
        assertThatCode(() -> callback.messageArrived("device/1/up", new MqttMessage(new byte[] { 1 })))
            .doesNotThrowAnyException();
    }

    @Test
    void shouldForgetUnsubscribedTopics() throws Exception {
        client.subscribe(List.of(new MqttV5Subscription("keep", 1), new MqttV5Subscription("remove", 0)));
        client.unsubscribe("remove");
        clearInvocations(inbound);
        callback.connectComplete(true, "tcp://localhost:1883");
        verify(inbound).subscribe(eq(new String[] { "keep" }), eq(new int[] { 1 }), eq(null),
                any(MqttActionListener.class));
    }

    @Test
    void shouldNotSubscribeAgainForInitialConnect() throws Exception {
        client.subscribe(new MqttV5Subscription("device/+", 1));
        clearInvocations(inbound);
        callback.connectComplete(false, "tcp://localhost:1883");
        verify(inbound, never()).subscribe(any(String[].class), any(int[].class), any(), any());
    }

    @Test
    void shouldRestoreSubscriptionsOnExplicitReconnect() throws Exception {
        client.subscribe(new MqttV5Subscription("device/+", 1));
        when(inbound.isConnected()).thenReturn(false);
        clearInvocations(inbound);
        client.connect();
        verify(inbound).subscribe(eq(new String[] { "device/+" }), eq(new int[] { 1 }));
    }

    @Test
    void shouldKeepPahoAsConnectionStateSource() {
        assertThat(client.isConnected()).isTrue();
        when(inbound.isConnected()).thenReturn(false);
        assertThat(client.isConnected()).isFalse();
    }

    @Test
    void shouldDisconnectBothClientsWhenInboundDisconnectFails() throws Exception {
        doThrow(new MqttException(32109)).when(inbound).disconnect();
        assertThatThrownBy(client::disconnect).isInstanceOf(MqttConnectionException.class);
        verify(outbound).disconnect();
    }

}
