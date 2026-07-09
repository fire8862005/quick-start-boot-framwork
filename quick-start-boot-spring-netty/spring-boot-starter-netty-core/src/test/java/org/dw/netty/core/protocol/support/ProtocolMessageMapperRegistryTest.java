package org.dw.netty.core.protocol.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.api.protocol.ProtocolMessageMapper;
import org.dw.netty.api.protocol.ProtocolMessageMapperRegistry;
import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder;
import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class ProtocolMessageMapperRegistryTest {

    @Test
    void shouldSelectSingleMatchedMapperByOrder() {
        ProtocolMessageMapperRegistry registry = new ProtocolMessageMapperRegistry();
        registry.register(new DisabledHeartbeatMapper());
        registry.register(new HeartbeatMapper());

        TestMessage message = registry.performExactlyOnce(
                ProtocolNames.PROTOBUF,
                MessageProto.Heartbeat.getDescriptor().getName(),
                MessageProto.Heartbeat.newBuilder().setClientId("c1").build());

        assertThat(message.clientId()).isEqualTo("c1");
    }

    @Test
    void shouldFailWhenNoMapperMatches() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        ProtocolMessageMapperRegistry registry = new ProtocolMessageMapperRegistry(
                new NettyRuntimeMetricsRecorder(meterRegistry)::recordMapperFailure);
        registry.register(new DisabledHeartbeatMapper());

        assertThatThrownBy(() -> registry.performExactlyOnce(
                ProtocolNames.PROTOBUF,
                MessageProto.Heartbeat.getDescriptor().getName(),
                MessageProto.Heartbeat.newBuilder().build()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No protocol message mapper matched");

        assertThat(meterRegistry.get("netty.protocol.mapper.failures.total")
                .tag("protocol", ProtocolNames.PROTOBUF)
                .tag("mapperKey", MessageProto.Heartbeat.getDescriptor().getName())
                .tag("reason", "no_match")
                .counter()
                .count()).isEqualTo(1.0);
    }

    @Test
    void shouldFailWhenMultipleMappersMatch() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        ProtocolMessageMapperRegistry registry = new ProtocolMessageMapperRegistry(
                new NettyRuntimeMetricsRecorder(meterRegistry)::recordMapperFailure);
        registry.register(new HeartbeatMapper());
        registry.register(new AnotherHeartbeatMapper());

        assertThatThrownBy(() -> registry.performExactlyOnce(
                ProtocolNames.PROTOBUF,
                MessageProto.Heartbeat.getDescriptor().getName(),
                MessageProto.Heartbeat.newBuilder().setClientId("c1").build()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Multiple protocol message mappers matched");

        assertThat(meterRegistry.get("netty.protocol.mapper.failures.total")
                .tag("protocol", ProtocolNames.PROTOBUF)
                .tag("mapperKey", MessageProto.Heartbeat.getDescriptor().getName())
                .tag("reason", "multiple_match")
                .counter()
                .count()).isEqualTo(1.0);
    }

    private static final class TestMessage extends org.dw.netty.api.message.AbstractMessage {

        private final String clientId;

        private TestMessage(String clientId) {
            this.clientId = clientId;
        }

        String clientId() {
            return clientId;
        }
    }

    private static class HeartbeatMapper implements ProtocolMessageMapper<MessageProto.Heartbeat, TestMessage> {
        @Override
        public String protocolName() {
            return ProtocolNames.PROTOBUF;
        }

        @Override
        public String mapperKey() {
            return MessageProto.Heartbeat.getDescriptor().getName();
        }

        @Override
        public boolean supports(MessageProto.Heartbeat inbound) {
            return true;
        }

        @Override
        public TestMessage map(MessageProto.Heartbeat inbound) {
            return new TestMessage(inbound.getClientId());
        }

        @Override
        public int getOrder() {
            return 20;
        }
    }

    private static final class AnotherHeartbeatMapper extends HeartbeatMapper {
        @Override
        public int getOrder() {
            return 30;
        }
    }

    private static final class DisabledHeartbeatMapper extends HeartbeatMapper {
        @Override
        public boolean supports(MessageProto.Heartbeat inbound) {
            return false;
        }

        @Override
        public int getOrder() {
            return 10;
        }
    }
}
