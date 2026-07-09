package org.dw.netty.core.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.api.protocol.AbstractProtocolDefinition;
import org.dw.netty.api.protocol.ProtocolErrorContext;
import org.dw.netty.api.protocol.ProtocolMessageExchangePattern;
import org.dw.netty.api.protocol.ProtocolMetadata;
import org.dw.netty.core.protocol.defaults.AbstractJsonProtocolDefinition;
import org.junit.jupiter.api.Test;

import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;

class ProtocolDefinitionRegistryTest {

    @Test
    void shouldKeepAvailableProtocolsSorted() {
        ProtocolDefinitionRegistry registry = new ProtocolDefinitionRegistry();

        registry.registerDefinition(new TestProtocolDefinition("custom-b"));
        registry.registerDefinition(new TestProtocolDefinition("custom-a"));
        registry.registerDefinition(new TestProtocolDefinition("custom-c"));

        assertThat(registry.getAvailableProtocols()).containsExactly("custom-a", "custom-b", "custom-c");
        assertThat(registry.getAvailableMetadata())
                .extracting(ProtocolMetadata::protocolName)
                .containsExactly("custom-a", "custom-b", "custom-c");
        assertThat(registry.snapshot()).containsOnlyKeys("custom-a", "custom-b", "custom-c");
    }

    @Test
    void shouldRejectBuiltinProtocolNameWhenNotUsingBuiltinBaseClass() {
        ProtocolDefinitionRegistry registry = new ProtocolDefinitionRegistry();

        assertThatThrownBy(() -> registry.registerDefinition(new TestProtocolDefinition(ProtocolNames.JSON)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Built-in protocol 'json'")
                .hasMessageContaining("AbstractJsonProtocolDefinition");
    }

    @Test
    void shouldAllowBuiltinProtocolOverrideViaBuiltinBaseClass() {
        ProtocolDefinitionRegistry registry = new ProtocolDefinitionRegistry();

        registry.registerDefinition(new AbstractJsonProtocolDefinition() {
            @Override
            protected void addProtocolSpecificInboundHandlers(
                    ChannelPipeline pipeline,
                    org.dw.netty.api.protocol.ProtocolRuntimeContext context) {
            }

            @Override
            protected void addProtocolSpecificOutboundHandlers(
                    ChannelPipeline pipeline,
                    org.dw.netty.api.protocol.ProtocolRuntimeContext context) {
            }
        });

        assertThat(registry.getAvailableProtocols()).containsExactly("json");
    }

    private static final class TestProtocolDefinition extends AbstractProtocolDefinition {

        private TestProtocolDefinition(String protocolName) {
            super(protocolName, ProtocolMessageExchangePattern.BUSINESS_MESSAGE, true);
        }

        @Override
        protected void addProtocolSpecificInboundHandlers(
                ChannelPipeline pipeline,
                org.dw.netty.api.protocol.ProtocolRuntimeContext context) {
        }

        @Override
        protected void addProtocolSpecificOutboundHandlers(
                ChannelPipeline pipeline,
                org.dw.netty.api.protocol.ProtocolRuntimeContext context) {
        }

        @Override
        public Object buildErrorResponse(ProtocolErrorContext context) {
            return null;
        }
    }
}
