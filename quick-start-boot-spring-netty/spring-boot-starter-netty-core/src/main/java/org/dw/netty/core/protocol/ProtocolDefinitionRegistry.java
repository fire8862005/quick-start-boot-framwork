package org.dw.netty.core.protocol;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.api.protocol.ProtocolDefinition;
import org.dw.netty.api.protocol.ProtocolMetadata;
import org.dw.netty.core.protocol.defaults.AbstractBinaryProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractHttpProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractJsonProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractProtobufProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractStringProtocolDefinition;

/**
 * 协议定义注册表。
 * <p>
 * 负责保存协议名与协议定义的唯一映射关系，并在注册期拒绝重复协议定义。
 * 对于框架内置协议，若应用层选择覆盖，则必须继承对应专用覆盖基类。
 */
public class ProtocolDefinitionRegistry {

    private static final Map<String, Class<? extends ProtocolDefinition>> BUILTIN_PROTOCOL_BASE_TYPES = Map.of(
            ProtocolNames.HTTP, AbstractHttpProtocolDefinition.class,
            ProtocolNames.STRING, AbstractStringProtocolDefinition.class,
            ProtocolNames.JSON, AbstractJsonProtocolDefinition.class,
            ProtocolNames.PROTOBUF, AbstractProtobufProtocolDefinition.class,
            ProtocolNames.BINARY, AbstractBinaryProtocolDefinition.class);

    private final Map<String, ProtocolDefinition> definitions = new ConcurrentHashMap<>();

    /**
     * 注册协议定义。
     */
    public void registerDefinition(ProtocolDefinition definition) {
        if (definition == null || definition.metadata() == null) {
            throw new IllegalArgumentException("protocol definition and metadata must not be null");
        }
        String protocolName = definition.metadata().protocolName();
        if (protocolName == null || protocolName.isBlank()) {
            throw new IllegalArgumentException("protocol name must not be blank");
        }
        validateBuiltinOverrideContract(protocolName, definition);
        ProtocolDefinition existing = definitions.putIfAbsent(protocolName, definition);
        if (existing != null && existing != definition) {
            // 协议名是运行时唯一入口，重复注册会直接导致 pipeline 组装目标不确定。
            throw new IllegalStateException("Duplicate protocol definition found: " + protocolName
                    + ", existing=" + existing.getClass().getName()
                    + ", incoming=" + definition.getClass().getName());
        }
    }

    /**
     * 校验内置协议覆盖约束。
     * <p>
     * 内置协议名只能由对应的专用覆盖基类（或其子类）实现，
     * 防止应用层用普通自定义协议定义直接占用框架内置协议名。
     */
    private void validateBuiltinOverrideContract(String protocolName, ProtocolDefinition definition) {
        Class<? extends ProtocolDefinition> requiredBaseType = BUILTIN_PROTOCOL_BASE_TYPES.get(protocolName);
        if (requiredBaseType == null) {
            return;
        }
        if (!requiredBaseType.isInstance(definition)) {
            throw new IllegalStateException("Built-in protocol '" + protocolName + "' must be overridden via "
                    + requiredBaseType.getSimpleName() + ", but got " + definition.getClass().getName());
        }
    }

    /**
     * 按协议名获取协议定义。
     */
    public ProtocolDefinition getDefinition(String protocolName) {
        return definitions.get(protocolName);
    }

    /**
     * 返回当前可用协议名，按字典序输出。
     */
    public List<String> getAvailableProtocols() {
        return definitions.keySet().stream().sorted().toList();
    }

    /**
     * 返回当前可用协议元数据，按协议名输出。
     */
    public List<ProtocolMetadata> getAvailableMetadata() {
        return snapshot().values().stream().map(ProtocolDefinition::metadata).toList();
    }

    /**
     * 当前协议定义数量。
     */
    public int size() {
        return definitions.size();
    }

    /**
     * 返回当前注册表快照，便于测试与日志输出。
     */
    public Map<String, ProtocolDefinition> snapshot() {
        return definitions.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (left, right) -> right,
                        LinkedHashMap::new));
    }
}
