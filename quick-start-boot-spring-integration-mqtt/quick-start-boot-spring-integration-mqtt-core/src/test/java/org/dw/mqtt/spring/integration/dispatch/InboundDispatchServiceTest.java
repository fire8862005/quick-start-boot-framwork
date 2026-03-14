package org.dw.mqtt.spring.integration.dispatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.spring.integration.api.model.ProtocolSendRequest;
import org.dw.mqtt.spring.integration.api.spi.BusinessProtocolAdapter;
import org.dw.mqtt.spring.integration.api.spi.InboundInterceptor;
import org.dw.mqtt.spring.integration.api.spi.ProtocolMessageHandler;
import org.dw.mqtt.spring.integration.config.SpringIntegrationMqttProperties;
import org.junit.jupiter.api.Test;

class InboundDispatchServiceTest {

    @Test
    void shouldApplyInterceptorsThenDispatchToHandler() {
        AtomicReference<String> handledPayload = new AtomicReference<>();
        AtomicReference<String> protocolId = new AtomicReference<>();
        List<String> callOrder = new ArrayList<>();

        InboundDispatchService service = new InboundDispatchService(
                new ProtocolAdapterRegistry(List.of(new SampleAdapter()), new SpringIntegrationMqttProperties()),
                new ProtocolMessageHandlerRegistry(List.of(new SampleHandler(handledPayload, protocolId))),
                List.of(
                        new OrderedInterceptor(-10, callOrder, "first"),
                        new OrderedInterceptor(10, callOrder, "second")),
                (envelope, failure) -> {
                    throw new AssertionError("不应触发失败处理器", failure);
                });

        service.dispatch(new MqttInboundEnvelope(
                "client-a",
                "demo/topic",
                "hello".getBytes(),
                1,
                false,
                7,
                Instant.now(),
                Map.of()));

        assertThat(callOrder).containsExactly("first", "second");
        assertThat(handledPayload.get()).isEqualTo("hello");
        assertThat(protocolId.get()).isEqualTo("sample");
    }

    private static final class OrderedInterceptor implements InboundInterceptor {

        private final int order;
        private final List<String> callOrder;
        private final String name;

        private OrderedInterceptor(int order, List<String> callOrder, String name) {
            this.order = order;
            this.callOrder = callOrder;
            this.name = name;
        }

        @Override
        public int getOrder() {
            return order;
        }

        @Override
        public MqttInboundEnvelope intercept(MqttInboundEnvelope envelope) {
            callOrder.add(name);
            return envelope;
        }
    }

    private static final class SampleAdapter implements BusinessProtocolAdapter<String> {

        @Override
        public String protocolId() {
            return "sample";
        }

        @Override
        public Class<String> payloadType() {
            return String.class;
        }

        @Override
        public boolean supports(MqttInboundEnvelope envelope) {
            return envelope.topic().startsWith("demo/");
        }

        @Override
        public String decode(MqttInboundEnvelope envelope) {
            return new String(envelope.payload());
        }

        @Override
        public MqttOutboundEnvelope encode(ProtocolSendRequest<String> request) {
            return MqttOutboundEnvelope.of("demo/topic", request.payload().getBytes(), 1, false);
        }
    }

    private static final class SampleHandler implements ProtocolMessageHandler<String> {

        private final AtomicReference<String> handledPayload;
        private final AtomicReference<String> protocolId;

        private SampleHandler(AtomicReference<String> handledPayload, AtomicReference<String> protocolId) {
            this.handledPayload = handledPayload;
            this.protocolId = protocolId;
        }

        @Override
        public Class<String> payloadType() {
            return String.class;
        }

        @Override
        public void handle(String payload, MqttInboundEnvelope envelope) {
            handledPayload.set(payload);
            protocolId.set(String.valueOf(envelope.properties().get("protocolId")));
        }
    }
}
