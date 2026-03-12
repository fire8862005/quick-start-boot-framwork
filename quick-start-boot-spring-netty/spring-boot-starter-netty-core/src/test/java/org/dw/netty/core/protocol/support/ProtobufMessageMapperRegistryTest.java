package org.dw.netty.core.protocol.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.netty.core.message.MessageProto;
import org.junit.jupiter.api.Test;

class ProtobufMessageMapperRegistryTest {

    @Test
    void shouldSelectSingleMatchedMapperByOrder() {
        ProtobufMessageMapperRegistry registry = new ProtobufMessageMapperRegistry();
        registry.register(new DisabledHeartbeatMapper());
        registry.register(new HeartbeatMapper());

        TestMessage message = registry.performExactlyOnce(
                MessageProto.Heartbeat.getDescriptor().getName(),
                MessageProto.Heartbeat.newBuilder().setClientId("c1").build());

        assertThat(message.clientId()).isEqualTo("c1");
    }

    @Test
    void shouldFailWhenNoMapperMatches() {
        ProtobufMessageMapperRegistry registry = new ProtobufMessageMapperRegistry();
        registry.register(new DisabledHeartbeatMapper());

        assertThatThrownBy(() -> registry.performExactlyOnce(
                MessageProto.Heartbeat.getDescriptor().getName(),
                MessageProto.Heartbeat.newBuilder().build()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No protobuf mapper matched");
    }

    @Test
    void shouldFailWhenMultipleMappersMatch() {
        ProtobufMessageMapperRegistry registry = new ProtobufMessageMapperRegistry();
        registry.register(new HeartbeatMapper());
        registry.register(new AnotherHeartbeatMapper());

        assertThatThrownBy(() -> registry.performExactlyOnce(
                MessageProto.Heartbeat.getDescriptor().getName(),
                MessageProto.Heartbeat.newBuilder().setClientId("c1").build()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Multiple protobuf mappers matched");
    }

    private static final class TestMessage extends org.dw.netty.common.message.AbstractMessage {

        private final String clientId;

        private TestMessage(String clientId) {
            this.clientId = clientId;
        }

        String clientId() {
            return clientId;
        }
    }

    private static class HeartbeatMapper extends AbstractProtobufMessageMapper<MessageProto.Heartbeat, TestMessage> {

        @Override
        public TestMessage map(MessageProto.Heartbeat protobuf) {
            return new TestMessage(protobuf.getClientId());
        }

        @Override
        public boolean match(MessageProto.Heartbeat message) {
            return true;
        }

        @Override
        public String mark() {
            return this.inBoundMessageType.getSimpleName();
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
        public boolean match(MessageProto.Heartbeat message) {
            return false;
        }

        @Override
        public int getOrder() {
            return 10;
        }
    }
}
