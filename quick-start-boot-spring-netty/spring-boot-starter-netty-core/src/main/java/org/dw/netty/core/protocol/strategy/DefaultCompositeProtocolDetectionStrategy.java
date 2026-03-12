package org.dw.netty.core.protocol.strategy;

import java.util.List;

import org.dw.netty.common.protocol.CompositeProtocolDetectionStrategy;
import org.dw.netty.common.protocol.ProtocolDetectionStrategy;
import org.dw.netty.core.protocol.ProtocolDetectionRegistry;

import io.netty.buffer.ByteBuf;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class DefaultCompositeProtocolDetectionStrategy implements CompositeProtocolDetectionStrategy {

    private final ProtocolDetectionRegistry registry;

    public DefaultCompositeProtocolDetectionStrategy(ProtocolDetectionRegistry registry) {
        this.registry = registry;
    }

    @Override
    public String detectProtocol(ByteBuf buffer) {
        List<ProtocolDetectionStrategy> strategies = registry.getStrategies();
        if (strategies.isEmpty()) {
            log.warn("No protocol detection strategies registered");
            return null;
        }

        for (ProtocolDetectionStrategy strategy : strategies) {
            try {
                String protocol = strategy.detectProtocol(buffer);
                if (protocol != null) {
                    log.debug("Detected protocol {} via {}", protocol, strategy.getName());
                    return protocol;
                }
            } catch (Exception exception) {
                log.warn("Protocol detection strategy {} failed: {}",
                        strategy.getName(), exception.getMessage());
            }
        }

        log.debug("No protocol detected by registered strategies");
        return null;
    }

    @Override
    public String getName() {
        return "default-composite-protocol-detection";
    }

    @Override
    public int getOrder() {
        return 0;
    }
}
