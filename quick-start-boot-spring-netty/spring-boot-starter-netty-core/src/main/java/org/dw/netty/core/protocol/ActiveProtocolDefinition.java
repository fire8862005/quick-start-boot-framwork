package org.dw.netty.core.protocol;

import java.util.List;
import java.util.Map;

import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.api.protocol.ProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractBinaryProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractHttpProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractJsonProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractProtobufProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractStringProtocolDefinition;

/**
 * 启动期解析完成的唯一活动协议定义。
 */
public record ActiveProtocolDefinition(ProtocolDefinition definition) {

    private static final Map<String, Class<? extends ProtocolDefinition>> BUILTIN_BASE_TYPES = Map.of(
            ProtocolNames.HTTP, AbstractHttpProtocolDefinition.class, ProtocolNames.STRING,
            AbstractStringProtocolDefinition.class, ProtocolNames.JSON, AbstractJsonProtocolDefinition.class,
            ProtocolNames.PROTOBUF, AbstractProtobufProtocolDefinition.class, ProtocolNames.BINARY,
            AbstractBinaryProtocolDefinition.class);

    public ActiveProtocolDefinition(String selectedProtocol, List<ProtocolDefinition> candidates) {
        this(resolve(selectedProtocol, candidates));
    }

    public ActiveProtocolDefinition {
        if (definition == null || definition.metadata() == null) {
            throw new IllegalArgumentException("active protocol definition and metadata must not be null");
        }
    }

    public String protocolName() {
        return definition.metadata().protocolName();
    }

    private static ProtocolDefinition resolve(String selectedProtocol, List<ProtocolDefinition> candidates) {
        if (selectedProtocol == null || selectedProtocol.isBlank()) {
            throw new IllegalArgumentException("selected protocol must not be blank");
        }
        if (ProtocolNames.isReservedProtocol(selectedProtocol)) {
            throw new IllegalStateException(
                    "Protocol is reserved only and has no runnable definition: " + selectedProtocol);
        }
        List<ProtocolDefinition> matches = candidates.stream()
            .filter(candidate -> candidate.metadata() != null)
            .filter(candidate -> selectedProtocol.equals(candidate.metadata().protocolName()))
            .toList();
        if (matches.isEmpty()) {
            throw new IllegalStateException("No protocol definition found: " + selectedProtocol);
        }
        if (matches.size() > 1) {
            throw new IllegalStateException("Duplicate protocol definition found: " + selectedProtocol);
        }
        ProtocolDefinition definition = matches.get(0);
        Class<? extends ProtocolDefinition> requiredType = BUILTIN_BASE_TYPES.get(selectedProtocol);
        if (requiredType != null && !requiredType.isInstance(definition)) {
            throw new IllegalStateException("Built-in protocol '" + selectedProtocol + "' must be overridden via "
                    + requiredType.getSimpleName() + ", but got " + definition.getClass().getName());
        }
        return definition;
    }

}
