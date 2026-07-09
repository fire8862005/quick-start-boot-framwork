package org.dw.netty.api.protocol;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.dw.netty.api.message.Message;
import org.springframework.core.Ordered;

/**
 * 协议消息映射注册表。
 * <p>
 * 按“协议名 + mapperKey”归档映射器，并在运行时选择唯一映射器执行转换。
 */
public class ProtocolMessageMapperRegistry {

    /**
     * 映射失败记录器。
     * <p>
     * API 层只暴露最小回调口径，具体指标系统由 core/autoconfigure 适配。
     */
    @FunctionalInterface
    public interface FailureRecorder {
        void record(String protocolName, String mapperKey, String reason);
    }

    private static final FailureRecorder NOOP_FAILURE_RECORDER = (protocolName, mapperKey, reason) -> {
    };

    private final Map<String, Map<String, Collection<ProtocolMessageMapper<?, ?>>>> mappersByProtocol =
            new ConcurrentHashMap<>();
    private final FailureRecorder failureRecorder;

    public ProtocolMessageMapperRegistry() {
        this(NOOP_FAILURE_RECORDER);
    }

    public ProtocolMessageMapperRegistry(FailureRecorder failureRecorder) {
        this.failureRecorder = failureRecorder == null ? NOOP_FAILURE_RECORDER : failureRecorder;
    }

    public void register(ProtocolMessageMapper<?, ?> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        String protocolName = mapper.protocolName();
        String mapperKey = mapper.mapperKey();
        if (protocolName == null || protocolName.isBlank()) {
            throw new IllegalArgumentException("mapper protocolName must not be blank");
        }
        if (mapperKey == null || mapperKey.isBlank()) {
            throw new IllegalArgumentException("mapper key must not be blank");
        }
        mappersByProtocol
                .computeIfAbsent(protocolName, ignored -> new ConcurrentHashMap<>())
                .computeIfAbsent(mapperKey, ignored -> ConcurrentHashMap.newKeySet())
                .add(mapper);
    }

    public int size() {
        return mappersByProtocol.values().stream()
                .flatMap(protocolMappers -> protocolMappers.values().stream())
                .mapToInt(Collection::size)
                .sum();
    }

    public int size(String protocolName) {
        return Optional.ofNullable(mappersByProtocol.get(protocolName))
                .stream()
                .flatMap(protocolMappers -> protocolMappers.values().stream())
                .mapToInt(Collection::size)
                .sum();
    }

    public Map<String, Map<String, List<ProtocolMessageMapper<?, ?>>>> snapshot() {
        return mappersByProtocol.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        protocolEntry -> protocolEntry.getValue().entrySet().stream()
                                .sorted(Map.Entry.comparingByKey())
                                .collect(Collectors.toMap(
                                        Map.Entry::getKey,
                                        mapperEntry -> mapperEntry.getValue().stream()
                                                .sorted(Comparator.comparingInt(Ordered::getOrder)
                                                        .thenComparing(mapper -> mapper.getClass().getName()))
                                                .toList(),
                                        (left, right) -> right,
                                        LinkedHashMap::new)),
                        (left, right) -> right,
                        LinkedHashMap::new));
    }

    public <R, S extends Message> S performExactlyOnce(String protocolName, String mapperKey, R message) {
        List<ProtocolMessageMapper<R, S>> matchedMappers = Optional.ofNullable(mappersByProtocol.get(protocolName))
                .map(protocolMappers -> protocolMappers.get(mapperKey))
                .orElseGet(LinkedHashSet::new)
                .stream()
                .map(ProtocolMessageMapperRegistry::<R, S>cast)
                .filter(mapper -> mapper.supports(message))
                .sorted(Comparator.comparingInt(Ordered::getOrder)
                        .thenComparing(mapper -> mapper.getClass().getName()))
                .toList();
        if (matchedMappers.isEmpty()) {
            failureRecorder.record(protocolName, mapperKey, "no_match");
            throw new IllegalStateException("No protocol message mapper matched, protocol: " + protocolName
                    + ", key: " + mapperKey + ", message: " + message.getClass().getSimpleName());
        }
        if (matchedMappers.size() > 1) {
            failureRecorder.record(protocolName, mapperKey, "multiple_match");
            throw new IllegalStateException("Multiple protocol message mappers matched, protocol: " + protocolName
                    + ", key: " + mapperKey + ", message: " + message.getClass().getSimpleName()
                    + ", matched mappers: " + matchedMappers.size());
        }
        return matchedMappers.get(0).map(message);
    }

    @SuppressWarnings("unchecked")
    private static <R, S extends Message> ProtocolMessageMapper<R, S> cast(ProtocolMessageMapper<?, ?> mapper) {
        return (ProtocolMessageMapper<R, S>) mapper;
    }
}
