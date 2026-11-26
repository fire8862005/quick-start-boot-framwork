package org.dw.mqtt.v5.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.dw.mqtt.v5.api.MqttV5BusinessProtocolAdapter;
import org.dw.mqtt.v5.api.MqttV5InboundInterceptor;
import org.dw.mqtt.v5.api.MqttV5ProtocolMessageHandler;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MqttV5InboundDispatchServiceTest {

    private final MqttV5InboundEnvelope envelope = new MqttV5InboundEnvelope("in", "a/b", new byte[0], 1, false, 1,
            null, org.dw.mqtt.v5.model.MqttV5Properties.empty());

    @SuppressWarnings("unchecked")
    private final MqttV5BusinessProtocolAdapter<String> adapter = mock(MqttV5BusinessProtocolAdapter.class);

    @SuppressWarnings("unchecked")
    private final MqttV5ProtocolMessageHandler<String> handler = mock(MqttV5ProtocolMessageHandler.class);

    private final AtomicReference<Throwable> failure = new AtomicReference<>();

    @BeforeEach
    void prepare() {
        when(adapter.protocolId()).thenReturn("test");
        when(adapter.supports(envelope)).thenReturn(true);
        when(adapter.decode(envelope)).thenReturn("payload");
        when(handler.payloadType()).thenReturn(String.class);
    }

    @Test
    void shouldDispatchDecodedPayload() throws Exception {
        service(List.of(handler), List.of()).dispatch(envelope);
        verify(handler).handle("payload", envelope);
        assertThat(failure.get()).isNull();
    }

    @Test
    void shouldPreserveMissingHandlerConfigurationFailure() {
        service(List.of(), List.of()).dispatch(envelope);
        assertThat(failure.get()).isInstanceOf(MqttConfigurationException.class);
    }

    @Test
    void shouldPreserveBusinessFailureRetrySemantics() throws Exception {
        MqttException expected = new MqttException("RETRY", MqttExceptionCategory.BUSINESS, true, "retry", null,
                Map.of());
        doThrow(expected).when(handler).handle("payload", envelope);
        service(List.of(handler), List.of()).dispatch(envelope);
        assertThat(failure.get()).isSameAs(expected);
    }

    @Test
    void shouldRejectNullDecodeAsProtocolFailure() {
        when(adapter.decode(envelope)).thenReturn(null);
        service(List.of(handler), List.of()).dispatch(envelope);
        assertThat(failure.get()).isInstanceOfSatisfying(MqttException.class,
                error -> assertThat(error.getCategory()).isEqualTo(MqttExceptionCategory.PROTOCOL));
    }

    @Test
    void shouldPropagateFatalErrors() {
        LinkageError fatal = new LinkageError("fatal");
        when(adapter.decode(envelope)).thenThrow(fatal);
        assertThatThrownBy(() -> service(List.of(handler), List.of()).dispatch(envelope)).isSameAs(fatal);
        assertThat(failure.get()).isNull();
    }

    @Test
    void shouldWrapOrdinaryHandlerFailure() throws Exception {
        IllegalStateException expected = new IllegalStateException("business");
        doThrow(expected).when(handler).handle("payload", envelope);
        service(List.of(handler), List.of()).dispatch(envelope);
        assertThat(failure.get()).isInstanceOfSatisfying(MqttException.class, error -> {
            assertThat(error.getCategory()).isEqualTo(MqttExceptionCategory.BUSINESS);
            assertThat(error.isRetryable()).isFalse();
            assertThat(error.getCause()).isSameAs(expected);
        });
    }

    @Test
    void shouldWrapOrdinaryDecodeFailure() {
        IllegalArgumentException expected = new IllegalArgumentException("decode");
        when(adapter.decode(envelope)).thenThrow(expected);
        service(List.of(handler), List.of()).dispatch(envelope);
        assertThat(failure.get()).isInstanceOfSatisfying(MqttException.class, error -> {
            assertThat(error.getCategory()).isEqualTo(MqttExceptionCategory.PROTOCOL);
            assertThat(error.isRetryable()).isFalse();
            assertThat(error.getCause()).isSameAs(expected);
        });
    }

    @Test
    void shouldPreserveDecodeMqttFailure() {
        MqttException expected = new MqttConfigurationException("decode");
        when(adapter.decode(envelope)).thenThrow(expected);
        service(List.of(handler), List.of()).dispatch(envelope);
        assertThat(failure.get()).isSameAs(expected);
    }

    @Test
    void shouldRejectNullInterceptorResult() throws Exception {
        MqttV5InboundInterceptor interceptor = mock(MqttV5InboundInterceptor.class);
        when(interceptor.supports(envelope)).thenReturn(true);
        service(List.of(handler), List.of(interceptor)).dispatch(envelope);
        assertThat(failure.get()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldClassifyMissingAndAmbiguousRouteAsProtocolFailure() {
        when(adapter.supports(envelope)).thenReturn(false);
        service(List.of(handler), List.of()).dispatch(envelope);
        assertThat(failure.get()).isInstanceOfSatisfying(MqttException.class, error -> {
            assertThat(error.getCategory()).isEqualTo(MqttExceptionCategory.PROTOCOL);
            assertThat(error.getErrorCode()).isEqualTo("MQTT_V5_PROTOCOL_ROUTE_NOT_FOUND");
        });

        @SuppressWarnings("unchecked")
        MqttV5BusinessProtocolAdapter<String> another = mock(MqttV5BusinessProtocolAdapter.class);
        when(another.protocolId()).thenReturn("another");
        when(another.supports(envelope)).thenReturn(true);
        when(adapter.supports(envelope)).thenReturn(true);
        new MqttV5InboundDispatchService(new MqttV5ProtocolAdapterRegistry(List.of(adapter, another)),
                new MqttV5ProtocolMessageHandlerRegistry(List.of(handler)), List.of(),
                (message, error) -> failure.set(error))
            .dispatch(envelope);
        assertThat(failure.get()).isInstanceOfSatisfying(MqttException.class, error -> {
            assertThat(error.getCategory()).isEqualTo(MqttExceptionCategory.PROTOCOL);
            assertThat(error.getErrorCode()).isEqualTo("MQTT_V5_PROTOCOL_ROUTE_AMBIGUOUS");
        });
    }

    private MqttV5InboundDispatchService service(List<MqttV5ProtocolMessageHandler<?>> handlers,
            List<MqttV5InboundInterceptor> interceptors) {
        return new MqttV5InboundDispatchService(new MqttV5ProtocolAdapterRegistry(List.of(adapter)),
                new MqttV5ProtocolMessageHandlerRegistry(handlers), interceptors,
                (message, error) -> failure.set(error));
    }

}
