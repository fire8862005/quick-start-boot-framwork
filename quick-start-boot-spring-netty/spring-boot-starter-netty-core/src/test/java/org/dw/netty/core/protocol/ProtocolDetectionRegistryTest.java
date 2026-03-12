package org.dw.netty.core.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.netty.common.protocol.ProtocolDetectionStrategy;
import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;

class ProtocolDetectionRegistryTest {

    @Test
    void shouldSortStrategiesByOrder() {
        ProtocolDetectionRegistry registry = new ProtocolDetectionRegistry();

        registry.register(new SlowStrategy());
        registry.register(new FastStrategy());

        assertThat(registry.getStrategies())
                .extracting(ProtocolDetectionStrategy::getName)
                .containsExactly("fast", "slow");
        assertThat(registry.listRegisteredStrategies()).containsExactly("fast", "slow");
    }

    @Test
    void shouldIgnoreDuplicateStrategyTypeRegistration() {
        ProtocolDetectionRegistry registry = new ProtocolDetectionRegistry();

        assertThat(registry.register(new FastStrategy())).isTrue();
        assertThat(registry.register(new FastStrategy())).isFalse();
        assertThat(registry.size()).isEqualTo(1);
    }

    private static final class FastStrategy implements ProtocolDetectionStrategy {

        @Override
        public String detectProtocol(ByteBuf buffer) {
            return null;
        }

        @Override
        public String getName() {
            return "fast";
        }

        @Override
        public int getOrder() {
            return 10;
        }
    }

    private static final class SlowStrategy implements ProtocolDetectionStrategy {

        @Override
        public String detectProtocol(ByteBuf buffer) {
            return null;
        }

        @Override
        public String getName() {
            return "slow";
        }

        @Override
        public int getOrder() {
            return 50;
        }
    }
}
