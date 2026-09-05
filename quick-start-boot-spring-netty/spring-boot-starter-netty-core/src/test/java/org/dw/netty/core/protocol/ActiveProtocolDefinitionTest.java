package org.dw.netty.core.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.api.protocol.AbstractProtocolDefinition;
import org.dw.netty.api.protocol.ProtocolDispatchMode;
import org.dw.netty.api.protocol.ProtocolErrorContext;
import org.dw.netty.api.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.protocol.defaults.AbstractJsonProtocolDefinition;
import org.junit.jupiter.api.Test;

import io.netty.channel.ChannelPipeline;

class ActiveProtocolDefinitionTest {

    @Test
    void shouldResolveExactlyOneSelectedProtocol() {
        TestProtocolDefinition definition = new TestProtocolDefinition("custom-test");
        ActiveProtocolDefinition active = new ActiveProtocolDefinition("custom-test", List.of(definition));
        assertThat(active.definition()).isSameAs(definition);
        assertThat(active.protocolName()).isEqualTo("custom-test");
    }

    @Test
    void shouldRejectMissingDuplicateAndReservedProtocols() {
        assertThatThrownBy(() -> new ActiveProtocolDefinition("missing", List.of()))
            .hasMessageContaining("No protocol definition");
        assertThatThrownBy(() -> new ActiveProtocolDefinition("custom-test",
                List.of(new TestProtocolDefinition("custom-test"), new TestProtocolDefinition("custom-test"))))
            .hasMessageContaining("Duplicate protocol definition");
        assertThatThrownBy(() -> new ActiveProtocolDefinition(ProtocolNames.CUSTOM, List.of()))
            .hasMessageContaining("reserved only");
    }

    @Test
    void shouldRequireBuiltinOverrideBaseType() {
        assertThatThrownBy(() -> new ActiveProtocolDefinition(ProtocolNames.JSON,
                List.of(new TestProtocolDefinition(ProtocolNames.JSON))))
            .hasMessageContaining("AbstractJsonProtocolDefinition");
        assertThat(new ActiveProtocolDefinition(ProtocolNames.JSON, List.of(new AbstractJsonProtocolDefinition() {
            @Override
            protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline,
                    ProtocolRuntimeContext context) {
            }

            @Override
            protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline,
                    ProtocolRuntimeContext context) {
            }
        })).protocolName()).isEqualTo(ProtocolNames.JSON);
    }

    private static final class TestProtocolDefinition extends AbstractProtocolDefinition {

        private TestProtocolDefinition(String name) {
            super(name, ProtocolDispatchMode.BUSINESS_MESSAGE);
        }

        @Override
        protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
        }

        @Override
        protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
        }

        @Override
        public Object buildErrorResponse(ProtocolErrorContext context) {
            return null;
        }

    }

}
