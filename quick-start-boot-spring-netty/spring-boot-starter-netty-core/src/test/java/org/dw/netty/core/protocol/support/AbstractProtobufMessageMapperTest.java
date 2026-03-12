package org.dw.netty.core.protocol.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.netty.common.message.AbstractMessage;
import org.dw.netty.core.message.MessageProto;
import org.junit.jupiter.api.Test;

class AbstractProtobufMessageMapperTest {

    @Test
    void shouldResolveInboundAndOutboundGenericTypes() {
        TestMapper mapper = new TestMapper();

        assertThat(mapper.getInBoundMessageType()).isEqualTo(MessageProto.Heartbeat.class);
        assertThat(mapper.getOutBoundMessageType()).isEqualTo(TestMessage.class);
    }

    private static final class TestMapper extends AbstractProtobufMessageMapper<MessageProto.Heartbeat, TestMessage> {

        @Override
        public TestMessage map(MessageProto.Heartbeat protobuf) {
            return new TestMessage();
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
            return 0;
        }
    }

    private static final class TestMessage extends AbstractMessage {
    }
}
