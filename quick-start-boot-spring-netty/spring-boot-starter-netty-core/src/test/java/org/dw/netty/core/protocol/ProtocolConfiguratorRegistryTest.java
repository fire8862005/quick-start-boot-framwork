package org.dw.netty.core.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.netty.channel.socket.SocketChannel;

class ProtocolConfiguratorRegistryTest {

    @Test
    void shouldKeepAvailableProtocolsSorted() {
        ProtocolConfiguratorRegistry registry = new ProtocolConfiguratorRegistry();

        registry.registerConfigurator("string-v1", new TestConfigurator("string-v1"));
        registry.registerConfigurator("binary", new TestConfigurator("binary"));
        registry.registerConfigurator("json-v1", new TestConfigurator("json-v1"));

        assertThat(registry.getAvailableProtocols()).containsExactly("binary", "json-v1", "string-v1");
        assertThat(registry.snapshot()).containsOnlyKeys("binary", "json-v1", "string-v1");
    }

    private record TestConfigurator(String protocolName) implements ProtocolPipelineConfigurator {

        @Override
        public String getProtocolName() {
            return protocolName;
        }

        @Override
        public void configure(SocketChannel ch) {
        }
    }
}
