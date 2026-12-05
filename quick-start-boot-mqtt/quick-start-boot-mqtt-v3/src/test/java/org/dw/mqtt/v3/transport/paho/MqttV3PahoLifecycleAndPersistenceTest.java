package org.dw.mqtt.v3.transport.paho;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import org.dw.mqtt.common.exception.MqttConnectionException;
import org.dw.mqtt.common.support.DefaultMqttExceptionTranslator;
import org.dw.mqtt.v3.config.MqttV3Properties;
import org.dw.mqtt.v3.model.MqttV3Subscription;
import org.eclipse.paho.client.mqttv3.IMqttToken;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttPersistenceException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.eclipse.paho.client.mqttv3.persist.MqttDefaultFilePersistence;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;

class MqttV3PahoLifecycleAndPersistenceTest {

    @Test
    void shouldSelectMemoryPersistenceForStatelessAndFilePersistenceForPersistent() {
        assertThat(MqttV3PahoRawClient.createPersistence(false)).isInstanceOf(MemoryPersistence.class);
        assertThat(MqttV3PahoRawClient.createPersistence(true)).isInstanceOf(MqttDefaultFilePersistence.class);
    }

    @Test
    void shouldCreateAndCloseStatelessClientWhenUserDirIsNotWritable(@TempDir Path tempDir) throws Exception {
        Path notADirectory = Files.writeString(tempDir.resolve("readonly-file"), "x");
        String originalUserDir = System.getProperty("user.dir");
        try {
            System.setProperty("user.dir", notADirectory.toString());
            MqttV3Properties stateless = baseProperties(true, null, null);
            try (MqttV3PahoRawClient client = new MqttV3PahoRawClient(stateless, null,
                    new DefaultMqttExceptionTranslator())) {
                assertThat(stateless.getInbound().getClientId()).startsWith("v3-in-");
                assertThat(stateless.getOutbound().getClientId()).startsWith("v3-out-");
            }

            MqttV3Properties persistent = baseProperties(false, "v3-persist-in", "v3-persist-out");
            assertThatThrownBy(() -> new MqttV3PahoRawClient(persistent, null, new DefaultMqttExceptionTranslator()))
                .isInstanceOf(MqttPersistenceException.class);
        }
        finally {
            System.setProperty("user.dir", originalUserDir);
        }
    }

    @Test
    void shouldUseFilePersistenceForPersistentSessionAndCloseCleanly(@TempDir Path tempDir) throws Exception {
        String originalUserDir = System.getProperty("user.dir");
        try {
            System.setProperty("user.dir", tempDir.toString());
            MqttV3Properties persistent = baseProperties(false, "v3-file-in", "v3-file-out");
            MqttV3PahoRawClient client = new MqttV3PahoRawClient(persistent, null,
                    new DefaultMqttExceptionTranslator());
            client.destroy();
            assertThat(client.isConnected()).isFalse();
            assertThatThrownBy(client::connect).isInstanceOf(MqttConnectionException.class);
            try (var dirs = Files.list(tempDir)) {
                assertThat(dirs).isEmpty();
            }
        }
        finally {
            System.setProperty("user.dir", originalUserDir);
        }
    }

    @Test
    void shouldCloseNeverConnectedClientsWithoutDisconnectAndBeIdempotent() throws Exception {
        MqttAsyncClient inbound = mock(MqttAsyncClient.class);
        MqttAsyncClient outbound = mock(MqttAsyncClient.class);
        MqttConnectOptions inboundOptions = options();
        MqttConnectOptions outboundOptions = options();
        MqttV3PahoRawClient client = new MqttV3PahoRawClient(baseProperties(true, "in", "out"), null,
                new DefaultMqttExceptionTranslator(), inbound, outbound, inboundOptions, outboundOptions);

        client.destroy();
        client.destroy();

        verify(inbound, never()).disconnect();
        verify(outbound, never()).disconnect();
        verify(inbound, times(1)).close(true);
        verify(outbound, times(1)).close(true);
        assertThat(client.isConnected()).isFalse();
        assertThatThrownBy(client::connect).isInstanceOf(MqttConnectionException.class);
    }

    @Test
    void shouldKeepPahoAutomaticReconnectDisabledWhenFrameworkReconnectIsConfigured() {
        MqttV3Properties properties = baseProperties(true, "in", "out");
        properties.getConnection().setAutomaticReconnect(true);

        assertThat(MqttV3PahoRawClient.buildOptions(properties).isAutomaticReconnect()).isFalse();
    }

    @Test
    void shouldGracefullyDisconnectConnectedClientsAndFallbackToForceCloseWhenConnectingOrReconnecting()
            throws Exception {
        MqttAsyncClient inbound = mock(MqttAsyncClient.class);
        MqttAsyncClient outbound = mock(MqttAsyncClient.class);
        IMqttToken disconnectToken = mock(IMqttToken.class);
        when(inbound.isConnected()).thenReturn(true);
        when(inbound.disconnect()).thenReturn(disconnectToken);
        when(outbound.isConnected()).thenReturn(false);
        doThrow(new MqttException(MqttException.REASON_CODE_CONNECT_IN_PROGRESS)).doNothing()
            .when(outbound)
            .close(true);

        MqttV3PahoRawClient client = new MqttV3PahoRawClient(baseProperties(true, "in", "out"), null,
                new DefaultMqttExceptionTranslator(), inbound, outbound, options(), options());
        client.destroy();

        InOrder inboundOrder = inOrder(inbound, disconnectToken);
        inboundOrder.verify(inbound).disconnect();
        inboundOrder.verify(disconnectToken).waitForCompletion(30000L);
        inboundOrder.verify(inbound).close(true);

        InOrder outboundOrder = inOrder(outbound);
        outboundOrder.verify(outbound).close(true);
        outboundOrder.verify(outbound).disconnectForcibly(0L, 0L, false);
        outboundOrder.verify(outbound).close(true);
    }

    @Test
    void shouldForceDisconnectAndStillCloseOutboundWhenInboundGracefulDisconnectFails() throws Exception {
        MqttAsyncClient inbound = mock(MqttAsyncClient.class);
        MqttAsyncClient outbound = mock(MqttAsyncClient.class);
        when(inbound.isConnected()).thenReturn(true);
        when(inbound.disconnect()).thenThrow(new MqttException(MqttException.REASON_CODE_CLIENT_TIMEOUT));
        when(outbound.isConnected()).thenReturn(false);

        MqttV3PahoRawClient client = new MqttV3PahoRawClient(baseProperties(true, "in", "out"), null,
                new DefaultMqttExceptionTranslator(), inbound, outbound, options(), options());
        client.destroy();

        verify(inbound).disconnectForcibly(0L, 0L, false);
        verify(inbound).close(true);
        verify(outbound).close(true);
    }

    @Test
    void shouldAllowReconnectAfterExplicitDisconnect() throws Exception {
        MqttAsyncClient inbound = mock(MqttAsyncClient.class);
        MqttAsyncClient outbound = mock(MqttAsyncClient.class);
        IMqttToken token = mock(IMqttToken.class);
        when(inbound.connect(any(MqttConnectOptions.class))).thenReturn(token);
        when(outbound.connect(any(MqttConnectOptions.class))).thenReturn(token);
        when(inbound.disconnect()).thenReturn(token);
        when(outbound.disconnect()).thenReturn(token);
        when(inbound.subscribe(any(String[].class), any(int[].class))).thenReturn(token);
        when(inbound.isConnected()).thenReturn(true, true, false);
        when(outbound.isConnected()).thenReturn(true, false);

        MqttConnectOptions inboundOptions = options();
        MqttConnectOptions outboundOptions = options();
        MqttV3PahoRawClient client = new MqttV3PahoRawClient(baseProperties(true, "in", "out"), null,
                new DefaultMqttExceptionTranslator(), inbound, outbound, inboundOptions, outboundOptions);
        client.subscribe(new MqttV3Subscription("device/+/up", 1));
        client.disconnect();
        client.connect();

        verify(inbound, times(1)).connect(inboundOptions);
        verify(outbound, times(1)).connect(outboundOptions);
        verify(inbound, times(2)).subscribe(any(String[].class), any(int[].class));
    }

    private static MqttV3Properties baseProperties(boolean cleanSession, String inboundClientId,
            String outboundClientId) {
        MqttV3Properties properties = new MqttV3Properties();
        properties.getConnection().setUris(new String[] { "tcp://localhost:1883" });
        properties.getConnection().setCleanSession(cleanSession);
        properties.getInbound().setClientId(inboundClientId);
        properties.getOutbound().setClientId(outboundClientId);
        return properties;
    }

    private static MqttConnectOptions options() {
        MqttConnectOptions options = new MqttConnectOptions();
        options.setAutomaticReconnect(true);
        return options;
    }

}
