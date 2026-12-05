package org.dw.mqtt.v5.transport.paho;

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
import org.dw.mqtt.v5.config.MqttV5Properties;
import org.dw.mqtt.v5.model.MqttV5Subscription;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttClientException;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.client.persist.MqttDefaultFilePersistence;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttPersistenceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;

class MqttV5PahoLifecycleAndPersistenceTest {

    @Test
    void shouldSelectMemoryPersistenceForStatelessAndFilePersistenceForPersistent() {
        assertThat(MqttV5PahoRawClient.createPersistence(false)).isInstanceOf(MemoryPersistence.class);
        assertThat(MqttV5PahoRawClient.createPersistence(true)).isInstanceOf(MqttDefaultFilePersistence.class);
    }

    @Test
    void shouldCreateAndCloseStatelessClientWhenUserDirIsNotWritable(@TempDir Path tempDir) throws Exception {
        Path notADirectory = Files.writeString(tempDir.resolve("readonly-file"), "x");
        String originalUserDir = System.getProperty("user.dir");
        try {
            System.setProperty("user.dir", notADirectory.toString());
            MqttV5Properties stateless = baseProperties(true, 0L, null, null);
            try (MqttV5PahoRawClient client = new MqttV5PahoRawClient(stateless, null,
                    new DefaultMqttExceptionTranslator())) {
                assertThat(stateless.getInbound().getClientId()).startsWith("v5-in-");
                assertThat(stateless.getOutbound().getClientId()).startsWith("v5-out-");
            }

            MqttV5Properties persistent = baseProperties(true, 60L, "v5-persist-in", "v5-persist-out");
            assertThatThrownBy(() -> new MqttV5PahoRawClient(persistent, null, new DefaultMqttExceptionTranslator()))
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
            MqttV5Properties persistent = baseProperties(false, 60L, "v5-file-in", "v5-file-out");
            MqttV5PahoRawClient client = new MqttV5PahoRawClient(persistent, null,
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
        MqttConnectionOptions inboundOptions = options();
        MqttConnectionOptions outboundOptions = options();
        MqttV5PahoRawClient client = new MqttV5PahoRawClient(baseProperties(true, 0L, "in", "out"), null,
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
        MqttV5Properties properties = baseProperties(true, 0L, "in", "out");
        properties.getConnection().setAutomaticReconnect(true);

        assertThat(MqttV5PahoRawClient.buildOptions(properties).isAutomaticReconnect()).isFalse();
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
        doThrow(new MqttException(MqttClientException.REASON_CODE_CONNECT_IN_PROGRESS)).doNothing()
            .when(outbound)
            .close(true);

        MqttV5PahoRawClient client = new MqttV5PahoRawClient(baseProperties(true, 0L, "in", "out"), null,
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
        when(inbound.disconnect()).thenThrow(new MqttException(MqttClientException.REASON_CODE_CLIENT_TIMEOUT));
        when(outbound.isConnected()).thenReturn(false);

        MqttV5PahoRawClient client = new MqttV5PahoRawClient(baseProperties(true, 0L, "in", "out"), null,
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
        when(inbound.connect(any(MqttConnectionOptions.class))).thenReturn(token);
        when(outbound.connect(any(MqttConnectionOptions.class))).thenReturn(token);
        when(inbound.disconnect()).thenReturn(token);
        when(outbound.disconnect()).thenReturn(token);
        when(inbound.subscribe(any(String[].class), any(int[].class))).thenReturn(token);
        when(inbound.isConnected()).thenReturn(true, true, false);
        when(outbound.isConnected()).thenReturn(true, false);

        MqttConnectionOptions inboundOptions = options();
        MqttConnectionOptions outboundOptions = options();
        MqttV5PahoRawClient client = new MqttV5PahoRawClient(baseProperties(true, 0L, "in", "out"), null,
                new DefaultMqttExceptionTranslator(), inbound, outbound, inboundOptions, outboundOptions);
        client.subscribe(new MqttV5Subscription("device/+/up", 1));
        client.disconnect();
        client.connect();

        verify(inbound, times(1)).connect(inboundOptions);
        verify(outbound, times(1)).connect(outboundOptions);
        verify(inbound, times(2)).subscribe(any(String[].class), any(int[].class));
    }

    private static MqttV5Properties baseProperties(boolean cleanStart, Long sessionExpiryIntervalSeconds,
            String inboundClientId, String outboundClientId) {
        MqttV5Properties properties = new MqttV5Properties();
        properties.getConnection().setUris(new String[] { "tcp://localhost:1883" });
        properties.getConnection().setCleanStart(cleanStart);
        properties.getConnection().setSessionExpiryIntervalSeconds(sessionExpiryIntervalSeconds);
        properties.getInbound().setClientId(inboundClientId);
        properties.getOutbound().setClientId(outboundClientId);
        return properties;
    }

    private static MqttConnectionOptions options() {
        MqttConnectionOptions options = new MqttConnectionOptions();
        options.setAutomaticReconnect(true);
        return options;
    }

}
